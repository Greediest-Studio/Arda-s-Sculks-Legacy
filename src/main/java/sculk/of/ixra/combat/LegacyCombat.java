package sculk.of.ixra.combat;

import io.netty.buffer.ByteBuf;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import net.minecraft.entity.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.*;
import net.minecraft.potion.*;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.registries.IForgeRegistry;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.entity.EntityBehavior;
import sculk.of.ixra.entity.FireproofItemEntity;

/** Held arm bonuses and the server-authoritative Warden armour abilities. */
public final class LegacyCombat {
    public static final SimpleNetworkWrapper NETWORK=NetworkRegistry.INSTANCE.newSimpleChannel("arda_sculks");
    public static final Potion WARDEN_POWER = new Potion(false, 0x001d1d) {
        @Override public List<ItemStack> getCurativeItems(){return Collections.emptyList();}
        @Override public boolean shouldRender(PotionEffect effect){return false;}
        @Override public boolean shouldRenderInvText(PotionEffect effect){return false;}
        @Override public boolean shouldRenderHUD(PotionEffect effect){return false;}
    }.setRegistryName("sculks_of_arda","warden_power").setPotionName("effect.sculks_of_arda.warden_power");
    private static Method sonicParticles;
    private LegacyCombat(){ }
    public static void register(){
        MinecraftForge.EVENT_BUS.register(new LegacyCombat());
        NETWORK.registerMessage(AbilityHandler.class,AbilityMessage.class,0,Side.SERVER);
        LegacyParticles.register();
        try { sonicParticles=Class.forName("xy177.farmersfuturedelight.common.network.FFDNetwork").getMethod("sendSonicBoom",World.class,Vec3d.class,Vec3d.class); }
        catch(ReflectiveOperationException error){throw new IllegalStateException("FFD's sculk network API is required",error);}
    }
    public static void registerPotions(IForgeRegistry<Potion> registry){registry.register(WARDEN_POWER);}
    @SideOnly(Side.CLIENT) public static void registerClient(){sculk.of.ixra.client.entity.LegacyCombatClient.register();}
    public static void sonicParticles(World world,Vec3d start,Vec3d direction){
        if(world.isRemote)return;
        try{sonicParticles.invoke(null,world,start,direction);}catch(ReflectiveOperationException error){throw new IllegalStateException("FFD sonic boom packet failed",error);}
    }
    private static boolean item(ItemStack stack,String id){return !stack.isEmpty()&&new ResourceLocation("sculks_of_arda",id).equals(stack.getItem().getRegistryName());}
    @SubscribeEvent public void dropped(EntityJoinWorldEvent event){
        if(event.getWorld().isRemote||!(event.getEntity() instanceof EntityItem)||event.getEntity() instanceof FireproofItemEntity)return;
        EntityItem original=(EntityItem)event.getEntity();ItemStack stack=original.getItem();
        if(stack.isEmpty()||stack.getItem().getRegistryName()==null||!"sculks_of_arda".equals(stack.getItem().getRegistryName().getNamespace()))return;
        com.google.gson.JsonObject definition=LegacyContent.DEFINITIONS.get(stack.getItem().getRegistryName().getPath());
        if(definition==null||!LegacyContent.flag(definition,"fireproof"))return;
        FireproofItemEntity replacement=new FireproofItemEntity(event.getWorld());replacement.readFromNBT(original.writeToNBT(new NBTTagCompound()));replacement.setItem(stack);
        event.setCanceled(true);original.setDead();event.getWorld().spawnEntity(replacement);
    }
    private static boolean armour(EntityLivingBase entity){
        return item(entity.getItemStackFromSlot(EntityEquipmentSlot.HEAD),"warden_armor_helmet")&&item(entity.getItemStackFromSlot(EntityEquipmentSlot.CHEST),"warden_armor_chestplate")&&item(entity.getItemStackFromSlot(EntityEquipmentSlot.LEGS),"warden_armor_leggings")&&item(entity.getItemStackFromSlot(EntityEquipmentSlot.FEET),"warden_armor_boots");
    }
    private static void effect(EntityLivingBase entity,Potion potion,int ticks,int level){entity.addPotionEffect(new PotionEffect(potion,ticks,level,false,false));}
    @SubscribeEvent public void update(LivingEvent.LivingUpdateEvent event){
        EntityLivingBase entity=event.getEntityLiving();if(entity.world.isRemote)return;
        String held=entity.getHeldItemMainhand().isEmpty()?"":entity.getHeldItemMainhand().getItem().getRegistryName().toString();
        if(held.equals("sculks_of_arda:sculk_arms")||held.equals("sculks_of_arda:radioactive_sculk_arm")||held.equals("sculks_of_arda:golden_sculk_arms")||held.equals("sculks_of_arda:netherite_sculk_arm")||held.equals("sculks_of_arda:sculkerite_sculk_arm")){
            boolean radioactive=held.contains("radioactive"),golden=held.contains("golden"),netherite=held.contains("netherite")||held.contains("sculkerite");
            effect(entity,MobEffects.STRENGTH,3,golden?1:0);
            effect(entity,netherite?MobEffects.SPEED:MobEffects.LUCK,3,golden?1:0);
            effect(entity,MobEffects.JUMP_BOOST,3,1);effect(entity,MobEffects.RESISTANCE,3,netherite?2:golden||radioactive?1:0);
            if(radioactive)entity.removePotionEffect(MobEffects.POISON);
        }
        if(armour(entity)){effect(entity,MobEffects.HEALTH_BOOST,2,1);effect(entity,MobEffects.RESISTANCE,2,1);}
        long boostAt=entity.getEntityData().getLong("ArdaFeelingBoostAt");
        if(boostAt>0&&entity.world.getTotalWorldTime()>=boostAt){
            entity.getEntityData().removeTag("ArdaFeelingBoostAt");
            if(entity.isPotionActive(WARDEN_POWER)){effect(entity,MobEffects.HASTE,500,1);effect(entity,MobEffects.STRENGTH,500,2);effect(entity,MobEffects.SPEED,500,1);effect(entity,MobEffects.REGENERATION,500,2);}
        }
    }
    @SubscribeEvent public void hurt(LivingHurtEvent event){
        Entity attacker=event.getSource().getTrueSource();
        if(!(attacker instanceof EntityLivingBase)||attacker.world.isRemote||event.getSource().getImmediateSource()!=attacker)return;
        ItemStack held=((EntityLivingBase)attacker).getHeldItemMainhand();EntityLivingBase target=event.getEntityLiving();
        if(item(held,"radioactive_sculk_arm"))effect(target,MobEffects.POISON,80,1);
        if(item(held,"warden_sword")||item(held,"sculkerite_long_sword"))target.addVelocity(.3,.5,.3);
        if(item(held,"sculkerite_paxel")){effect(target,EntityBehavior.darkness(),60,1);effect(target,MobEffects.SLOWNESS,60,1);}
    }
    public static void activate(EntityPlayerMP player,int action){
        if(action<0||action>1||!player.isEntityAlive()||player.isSpectator()||!player.isSneaking()||!armour(player))return;
        for(EntityEquipmentSlot slot:EntityEquipmentSlot.values())if(slot.getSlotType()==EntityEquipmentSlot.Type.ARMOR&&player.getCooldownTracker().hasCooldown(player.getItemStackFromSlot(slot).getItem()))return;
        if(action==0){
            Vec3d start=player.getPositionEyes(1),direction=player.getLookVec();
            for(int step=1;step<=5;step++){
                Vec3d end=start.add(direction.scale(step));RayTraceResult trace=player.world.rayTraceBlocks(start,end,false,true,false);Vec3d center=trace==null?end:trace.hitVec;
                LegacyParticles.sonic(player.world,center);
                for(EntityLivingBase target:player.world.getEntitiesWithinAABB(EntityLivingBase.class,new AxisAlignedBB(center.x,center.y,center.z,center.x,center.y,center.z).grow(1.5)))if(target!=player)target.attackEntityFrom(new EntityDamageSource("sonic_boom",player).setDamageBypassesArmor(),5);
            }
            player.world.playSound(null,player.posX,player.posY,player.posZ,EntityBehavior.sound("entity.warden.sonic_boom"),SoundCategory.PLAYERS,3,1);
        }else{
            effect(player,WARDEN_POWER,600,0);effect(player,MobEffects.BLINDNESS,100,5);effect(player,MobEffects.NAUSEA,100,5);effect(player,EntityBehavior.darkness(),100,5);effect(player,MobEffects.SLOWNESS,100,5);effect(player,MobEffects.WEAKNESS,100,5);
            // The original procedure highlights its caster; the overlay supplies the Warden vision.
            effect(player,MobEffects.GLOWING,100,5);
            player.getEntityData().setLong("ArdaFeelingBoostAt",player.world.getTotalWorldTime()+100);
        }
        for(EntityEquipmentSlot slot:EntityEquipmentSlot.values())if(slot.getSlotType()==EntityEquipmentSlot.Type.ARMOR)player.getCooldownTracker().setCooldown(player.getItemStackFromSlot(slot).getItem(),action==0?1200:2500);
    }
    public static final class AbilityMessage implements IMessage{
        private int action;
        public AbilityMessage(){ }
        public AbilityMessage(int action){this.action=action;}
        @Override public void fromBytes(ByteBuf bytes){action=bytes.readUnsignedByte();}
        @Override public void toBytes(ByteBuf bytes){bytes.writeByte(action);}
    }
    public static final class AbilityHandler implements IMessageHandler<AbilityMessage,IMessage>{
        @Override public IMessage onMessage(AbilityMessage message,MessageContext context){
            EntityPlayerMP player=context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(()->activate(player,message.action));return null;
        }
    }
}
