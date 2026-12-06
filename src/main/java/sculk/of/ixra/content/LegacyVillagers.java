package sculk.of.ixra.content;

import com.google.gson.*;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.entity.IMerchant;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;
import net.minecraft.village.MerchantRecipe;
import net.minecraft.village.MerchantRecipeList;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerCareer;
import net.minecraftforge.fml.common.registry.VillagerRegistry.VillagerProfession;
import org.apache.logging.log4j.LogManager;
import sculk.of.ixra.compat.FfdCompatibility;
import xy177.farmersfuturedelight.common.FFDConfig;

/** Dark Villager trades, using FFD's experience, prices, workstations and restocking state. */
@Mod.EventBusSubscriber(modid="sculks_of_arda")
public final class LegacyVillagers {
    public static final VillagerProfession DARK_VILLAGER=new VillagerProfession("sculks_of_arda:dark_villager",
            "sculks_of_arda:textures/entity/villager/profession/dark_villager.png",
            "minecraft:textures/entity/zombie_villager/zombie_villager.png");
    public static final VillagerCareer DARK_CAREER=new VillagerCareer(DARK_VILLAGER,"dark_villager");
    private static final JsonArray TRADES=LegacyContent.read("trades.json").getAsJsonObject().getAsJsonArray("trades");
    private static final String MODERN_STATE="farmers_future_delight:modern_trades";
    private static final String SELECTION="sculks_of_arda:dark_trades";
    private static Constructor<?> modernRecipe;
    private static Method enable,getLevel,getExperience,isManaged,refresh;
    private static boolean initialized;
    static {
        for(JsonElement element:TRADES){
            final JsonObject definition=element.getAsJsonObject();
            DARK_CAREER.addTrade(definition.get("level").getAsInt(),new EntityVillager.ITradeList(){
                @Override public void addMerchantRecipe(IMerchant merchant,MerchantRecipeList offers,Random random){
                    if(!(merchant instanceof EntityVillager))return;
                    if(!available(definition))return;
                    EntityVillager villager=(EntityVillager)merchant;
                    if(initialized && managed(villager) && level(villager)<definition.get("level").getAsInt())return;
                    if(selected(villager,definition))addUnique(offers,createOffer(definition.get("id").getAsInt()));
                }
            });
        }
    }
    private LegacyVillagers(){ }
    @SubscribeEvent public static void register(RegistryEvent.Register<VillagerProfession> event){event.getRegistry().register(DARK_VILLAGER);}
    @SuppressWarnings("unchecked") public static void init(){
        if(!FFDConfig.modernVillagerSystem){
            LogManager.getLogger("ArdaVillagers").info("FFD modern villager management is disabled; Dark Villager uses vanilla careers and offers");
            return;
        }
        try{
            Class<?> restocking=Class.forName("xy177.farmersfuturedelight.common.registry.FFDVillagerRestocking");
            modernRecipe=Class.forName("xy177.farmersfuturedelight.common.registry.FFDModernMerchantRecipe").getConstructor(NBTTagCompound.class);
            enable=restocking.getMethod("enable",EntityVillager.class);getLevel=restocking.getMethod("getLevel",EntityVillager.class);
            getExperience=restocking.getMethod("getExperience",EntityVillager.class);isManaged=restocking.getMethod("isManaged",EntityVillager.class);refresh=restocking.getMethod("refreshPrices",EntityVillager.class);
            Class<?> workstations=Class.forName("xy177.farmersfuturedelight.common.registry.FFDProfessionWorkstations");
            workstations.getMethod("load").invoke(null);
            Class<?> matcher=Class.forName(workstations.getName()+"$BlockStateMatcher");
            Constructor<?> matcherConstructor=matcher.getDeclaredConstructor(Block.class,Integer.class,Map.class);matcherConstructor.setAccessible(true);
            List<Object> matchers=new ArrayList<>();
            for(String block:new String[]{"advanced_furnace","advanced_furnace_on"})matchers.add(matcherConstructor.newInstance(LegacyContent.block(block),null,Collections.emptyMap()));
            Class<?> mapping=Class.forName(workstations.getName()+"$WorkstationMapping");
            Constructor<?> mappingConstructor=mapping.getDeclaredConstructor(ResourceLocation.class,String.class,List.class);mappingConstructor.setAccessible(true);
            Object ownMapping=mappingConstructor.newInstance(DARK_VILLAGER.getRegistryName(),"dark_villager",matchers);
            Field byProfession=workstations.getDeclaredField("BY_PROFESSION");byProfession.setAccessible(true);
            ((Map<ResourceLocation,List<Object>>)byProfession.get(null)).put(DARK_VILLAGER.getRegistryName(),new ArrayList<>(Collections.singletonList(ownMapping)));
            // FFD caches workstation states; invalidate its cache after the in-memory registration.
            Class<?> index=Class.forName("xy177.farmersfuturedelight.common.registry.FFDWorkstationIndex");
            Field states=index.getDeclaredField("MAPPED_STATES");states.setAccessible(true);((Map<?,?>)states.get(null)).clear();
            initialized=true;
            for(int i=0;i<TRADES.size();i++)if(available(TRADES.get(i).getAsJsonObject()))createOffer(i);
            LogManager.getLogger("ArdaVillagers").info("Registered Dark Villager: {} source trade candidates in five levels, two offers per level; advanced furnace workstation",TRADES.size());
        }catch(ReflectiveOperationException error){throw new IllegalStateException("FFD 1.6.1 villager APIs are required",error);}
    }
    public static int tradeCount(){return TRADES.size();}
    public static MerchantRecipe createOffer(int index){
        JsonObject definition=TRADES.get(index).getAsJsonObject();
        if(!available(definition))return null;
        ItemStack buy=LegacyRecipes.stack(definition.get("buy")),sell=LegacyRecipes.stack(definition.get("sell"));
        ItemStack second=definition.has("buyB")?LegacyRecipes.stack(definition.get("buyB")):ItemStack.EMPTY;
        MerchantRecipe vanilla=new MerchantRecipe(buy,second,sell,0,definition.get("maxUses").getAsInt());
        if(!FFDConfig.modernVillagerSystem)return vanilla;
        NBTTagCompound tag=vanilla.writeToTags();
        tag.setBoolean("rewardExp",true);
        NBTTagCompound modern=new NBTTagCompound();modern.setInteger("experience",definition.get("experience").getAsInt());modern.setFloat("priceMultiplier",definition.get("priceMultiplier").getAsFloat());modern.setInteger("demand",0);
        tag.setTag("farmers_future_delight:offer",modern);
        if(modernRecipe==null)throw new IllegalStateException("Dark Villager FFD bridge not initialized");
        try{return (MerchantRecipe)modernRecipe.newInstance(tag);}
        catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot construct Dark Villager offer "+index,error);}
    }
    private static boolean managed(EntityVillager villager){if(!FFDConfig.modernVillagerSystem||!initialized)return false;try{return (Boolean)isManaged.invoke(null,villager);}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
    private static int level(EntityVillager villager){try{return (Integer)getLevel.invoke(null,villager);}catch(ReflectiveOperationException error){throw new IllegalStateException(error);}}
    private static boolean available(JsonObject definition){
        return availableStack(definition.get("buy"))&&availableStack(definition.get("sell"))
                &&(!definition.has("buyB")||availableStack(definition.get("buyB")));
    }
    private static boolean availableStack(JsonElement definition){
        String name;
        if(definition.isJsonPrimitive())name=definition.getAsString();
        else{JsonObject stack=definition.getAsJsonObject();name=stack.get(stack.has("item")?"item":"id").getAsString();}
        return !FfdCompatibility.resolveItem(name).isEmpty();
    }
    private static boolean selected(EntityVillager villager,JsonObject definition){
        int level=definition.get("level").getAsInt(),id=definition.get("id").getAsInt();
        NBTTagCompound state=villager.getEntityData().getCompoundTag(SELECTION);String key="level_"+level;
        if(!state.hasKey(key,11)){
            List<Integer> choices=new ArrayList<>();for(JsonElement element:TRADES){JsonObject option=element.getAsJsonObject();if(option.get("level").getAsInt()==level&&available(option))choices.add(option.get("id").getAsInt());}
            Collections.shuffle(choices,villager.getRNG());int count=Math.min(2,choices.size());int[] selected=new int[count];for(int i=0;i<count;i++)selected[i]=choices.get(i);
            state.setIntArray(key,selected);villager.getEntityData().setTag(SELECTION,state);
        }
        for(int selected:state.getIntArray(key))if(selected==id)return true;return false;
    }
    private static boolean addUnique(MerchantRecipeList recipes,MerchantRecipe candidate){
        if(candidate==null)return false;
        NBTTagCompound data=candidate.writeToTags();
        for(MerchantRecipe current:recipes){NBTTagCompound old=current.writeToTags();if(old.getCompoundTag("buy").equals(data.getCompoundTag("buy"))&&old.getCompoundTag("buyB").equals(data.getCompoundTag("buyB"))&&old.getCompoundTag("sell").equals(data.getCompoundTag("sell")))return false;}
        recipes.add(candidate);return true;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void tick(LivingEvent.LivingUpdateEvent event){
        if(!FFDConfig.modernVillagerSystem||!initialized||!(event.getEntityLiving() instanceof EntityVillager)||event.getEntityLiving().world.isRemote||event.getEntityLiving().ticksExisted%10!=0)return;
        EntityVillager villager=(EntityVillager)event.getEntityLiving();if(villager.getProfessionForge()!=DARK_VILLAGER||villager.isChild())return;
        try{
            enable.invoke(null,villager);if(!managed(villager))return;
            long worked=villager.getEntityData().getLong("farmers_future_delight:last_worked");
            NBTTagCompound own=villager.getEntityData().getCompoundTag(SELECTION);
            if(worked>own.getLong("lastWorkSound")){
                own.setLong("lastWorkSound",worked);villager.getEntityData().setTag(SELECTION,own);
                if(villager.world.getTotalWorldTime()-worked<=20)villager.playSound(SoundEvents.ENTITY_ZOMBIE_VILLAGER_CONVERTED,1,1);
            }
            int level=level(villager),experience=(Integer)getExperience.invoke(null,villager),before=level;
            int[] thresholds={0,10,70,150,250};while(level<5&&experience>=thresholds[level])level++;
            if(level!=before){
                NBTTagCompound state=villager.getEntityData().getCompoundTag(MODERN_STATE);state.setInteger("level",level);villager.getEntityData().setTag(MODERN_STATE,state);
                ObfuscationReflectionHelper.setPrivateValue(EntityVillager.class,villager,level,"field_175562_bw");
                villager.addPotionEffect(new PotionEffect(MobEffects.REGENERATION,200,0));villager.world.spawnEntity(new EntityXPOrb(villager.world,villager.posX,villager.posY+.5,villager.posZ,5*(level-before)));
            }
            // Forge's getRecipes returns an event-facing copy. Unlock the persistent
            // backing list so the offers survive the next query, restock and save.
            villager.getRecipes(null);
            MerchantRecipeList recipes=ObfuscationReflectionHelper.getPrivateValue(EntityVillager.class,villager,"field_70963_i");
            if(recipes==null)throw new IllegalStateException("Dark Villager backing offers were not initialized");
            boolean changed=level!=before;
            for(JsonElement element:TRADES){JsonObject definition=element.getAsJsonObject();if(definition.get("level").getAsInt()<=level&&available(definition)&&selected(villager,definition))changed|=addUnique(recipes,createOffer(definition.get("id").getAsInt()));}
            if(changed)refresh.invoke(null,villager);
        }catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot advance Dark Villager offers",error);}
    }
}
