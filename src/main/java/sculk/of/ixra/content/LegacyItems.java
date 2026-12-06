package sculk.of.ixra.content;

import com.google.gson.*;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.enchantment.*;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.*;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.*;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.*;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.entity.SculkArrowEntity;
import sculk.of.ixra.world.LegacyWorld;

import javax.annotation.Nullable;
import java.util.*;

public final class LegacyItems {
    private LegacyItems() {}
    private static final Map<String, ItemArmor.ArmorMaterial> ARMOR = new HashMap<>();
    public static Item create(JsonObject d) {
        String name = LegacyContent.text(d, "id", ""), base = LegacyContent.text(d, "base", "");
        Item item;
        if (name.equals("sculk_arrow_item")) item = new ItemArrow() { @Override public EntityArrow createArrow(World world, ItemStack stack, EntityLivingBase shooter) { return new SculkArrowEntity(world, shooter); } };
        else if (name.equals("sculk_bow") || name.equals("sculk_bow_pulling")) item = new Bow(d);
        else if (base.equals("ArmorItem")) item = armor(d);
        else if (base.equals("SwordItem")) item = new Sword(d);
        else if (base.equals("Item") && LegacyContent.decimal(d,"attack",0)>0) item = new Weapon(d);
        else if (LegacyContent.integer(d, "durability", 0) > 0 && !base.equals("Item")) item = base.equals("HoeItem") ? new Hoe(d) : new Tool(d);
        else if (LegacyContent.integer(d, "nutrition", 0) > 0) item = new Food(d);
        else item = new Simple(d);
        item.setMaxStackSize(LegacyContent.integer(d, "stack", 64));
        if (LegacyContent.integer(d, "durability", 0) > 0) { item.setMaxDamage(LegacyContent.integer(d, "durability", 0)); item.setMaxStackSize(1); }
        if (base.equals("ArmorItem")) item.setMaxStackSize(1);
        return item;
    }
    public static EnumRarity rarity(JsonObject d) {
        try { return EnumRarity.valueOf(LegacyContent.text(d, "rarity", "COMMON")); } catch (IllegalArgumentException e) { return EnumRarity.COMMON; }
    }
    @SideOnly(Side.CLIENT) public static void tooltips(JsonObject d, List<String> list) {
        if (d.has("tooltips")) for (JsonElement text : d.getAsJsonArray("tooltips")) {
            String key = text.getAsString(); if (!list.contains(I18n.translateToLocal(key))) list.add(I18n.translateToLocal(key));
        }
    }
    private static Item.ToolMaterial material(JsonObject d) {
        return EnumHelper.addToolMaterial("AS_" + LegacyContent.text(d, "id", "TOOL").toUpperCase(Locale.ROOT),
                LegacyContent.text(d, "id", "").contains("sculkerite") ? 4 : 0,
                LegacyContent.integer(d, "durability", 256), LegacyContent.decimal(d, "speed", 1), 0, LegacyContent.integer(d, "enchant", 0));
    }
    private static Multimap<String,AttributeModifier> attributes(Multimap<String,AttributeModifier> original,EntityEquipmentSlot slot,JsonObject definition) {
        Multimap<String,AttributeModifier> result=HashMultimap.create(original);
        if(slot==EntityEquipmentSlot.MAINHAND){
            result.removeAll(SharedMonsterAttributes.ATTACK_DAMAGE.getName());result.removeAll(SharedMonsterAttributes.ATTACK_SPEED.getName());
            result.put(SharedMonsterAttributes.ATTACK_DAMAGE.getName(),new AttributeModifier(UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF"),"Arda weapon damage",LegacyContent.decimal(definition,"attack",0),0));
            result.put(SharedMonsterAttributes.ATTACK_SPEED.getName(),new AttributeModifier(UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3"),"Arda weapon speed",LegacyContent.decimal(definition,"attackSpeed",-2.4F),0));
        }
        return result;
    }
    public static class Simple extends Item {
        protected final JsonObject definition;
        public Simple(JsonObject d) { definition = d; }
        @Override public EnumRarity getRarity(ItemStack stack) { return rarity(definition); }
        @SideOnly(Side.CLIENT) @Override public void addInformation(ItemStack stack, @Nullable World world, List<String> list, ITooltipFlag flag) { tooltips(definition, list); }
        @Override public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing face, float x, float y, float z) {
            if (!LegacyContent.text(definition, "id", "").equals("sculk_world")) return EnumActionResult.PASS;
            BlockPos target = pos.offset(face);
            if (!player.canPlayerEdit(target, face, player.getHeldItem(hand))) return EnumActionResult.FAIL;
            if (world.isRemote) return EnumActionResult.SUCCESS;
            if (LegacyWorld.activatePortal(world, target, player)) { if (!player.capabilities.isCreativeMode) player.getHeldItem(hand).damageItem(1, player); return EnumActionResult.SUCCESS; }
            return EnumActionResult.FAIL;
        }
        @Override public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
            if (LegacyContent.text(definition, "id", "").equals("ardas_sculks_book")) {
                player.openGui(SculksOfArdaMod.INSTANCE, 1, world, 0, 0, 0);
                return new ActionResult<>(EnumActionResult.SUCCESS, player.getHeldItem(hand));
            }
            return super.onItemRightClick(world, player, hand);
        }
    }
    public static class Tool extends ItemTool {
        protected final JsonObject definition; private final String kind;
        public Tool(JsonObject d) {
            super(LegacyContent.decimal(d, "attack", 1), LegacyContent.decimal(d, "attackSpeed", -2.4F), material(d), ImmutableSet.<Block>of());
            definition = d; String base = LegacyContent.text(d, "base", ""); String id = LegacyContent.text(d, "id", "");
            kind = base.equals("TieredItem") ? "paxel" : base.equals("SwordItem") ? "sword" : base.equals("AxeItem") ? "axe" : base.equals("ShovelItem") ? "shovel" : "pickaxe";
            if (kind.equals("paxel")) { setHarvestLevel("pickaxe", 4); setHarvestLevel("axe", 4); setHarvestLevel("shovel", 4); }
            else if (!kind.equals("sword")) setHarvestLevel(kind, id.contains("sculkerite") ? 4 : 0);
        }
        @Override public Set<String> getToolClasses(ItemStack stack) { return kind.equals("paxel") ? ImmutableSet.of("pickaxe", "axe", "shovel", "hoe") : kind.equals("sword") ? Collections.emptySet() : Collections.singleton(kind); }
        @Override public boolean canHarvestBlock(IBlockState state, ItemStack stack) {
            if (kind.equals("sword")) return state.getBlock() == Blocks.WEB;
            String needed = state.getBlock().getHarvestTool(state);
            if (needed != null && getToolClasses(stack).contains(needed)) return toolMaterial.getHarvestLevel() >= state.getBlock().getHarvestLevel(state);
            return kind.equals("paxel") || state.getMaterial().isToolNotRequired();
        }
        @Override public float getDestroySpeed(ItemStack stack, IBlockState state) {
            Material m = state.getMaterial();
            if (kind.equals("paxel")) return efficiency;
            if (kind.equals("axe") && (m == Material.WOOD || m == Material.PLANTS || m == Material.VINE)) return efficiency;
            if (kind.equals("pickaxe") && (m == Material.ROCK || m == Material.IRON || m == Material.ANVIL)) return efficiency;
            if (kind.equals("shovel") && (m == Material.GROUND || m == Material.GRASS || m == Material.SAND || m == Material.SNOW || m == Material.CLAY)) return efficiency;
            if (kind.equals("sword")) return state.getBlock() == Blocks.WEB ? 15 : m == Material.PLANTS || m == Material.VINE || m == Material.LEAVES ? 1.5F : 1;
            return 1;
        }
        @Override public boolean getIsRepairable(ItemStack target, ItemStack repair) { return repair.getItem() == LegacyContent.item(LegacyContent.text(definition, "repair", "sculk_ingot")); }
        @Override public boolean hitEntity(ItemStack stack,EntityLivingBase target,EntityLivingBase attacker){stack.damageItem(2,attacker);return true;}
        @Override public boolean onBlockDestroyed(ItemStack stack,World world,IBlockState state,BlockPos pos,EntityLivingBase entity){
            if(!world.isRemote&&state.getBlockHardness(world,pos)!=0)stack.damageItem(1,entity);
            if(!world.isRemote&&LegacyContent.text(definition,"id","").equals("sculkerite_hammer")&&entity instanceof net.minecraft.entity.player.EntityPlayerMP)hammer(world,pos,(net.minecraft.entity.player.EntityPlayerMP)entity);
            return true;
        }
        @Override public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) { return enchantment.type == EnumEnchantmentType.BREAKABLE || kind.equals("sword") && enchantment.type == EnumEnchantmentType.WEAPON || !kind.equals("sword") && enchantment.type == EnumEnchantmentType.DIGGER; }
        @Override public EnumRarity getRarity(ItemStack stack) { return rarity(definition); }
        @SideOnly(Side.CLIENT) @Override public void addInformation(ItemStack stack, @Nullable World world, List<String> list, ITooltipFlag flag) { tooltips(definition, list); }
        @Override public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing face, float x, float y, float z) {
            if (!player.canPlayerEdit(pos, face, player.getHeldItem(hand))) return EnumActionResult.FAIL;
            IBlockState state = world.getBlockState(pos); String path = state.getBlock().getRegistryName().getPath();
            if (kind.equals("axe") || kind.equals("paxel")) {
                String stripped = path.equals("sculk_log_log") ? "stripped_sculk_log" : path.startsWith("stripped_") ? "" : "stripped_" + path;
                Block target = LegacyContent.BLOCKS.get(stripped);
                if (target != null) {
                    IBlockState next = target.getDefaultState();
                    for (net.minecraft.block.properties.IProperty<?> p : state.getPropertyKeys()) if (p.getName().equals("axis")) for (net.minecraft.block.properties.IProperty<?> q : next.getPropertyKeys()) if (q.getName().equals("axis")) next = LegacyBlocks.Stateful.set(next, q, state.getValue(p).toString());
                    if (!world.isRemote) { world.setBlockState(pos, next, 3); player.getHeldItem(hand).damageItem(1, player); }
                    return EnumActionResult.SUCCESS;
                }
            }
            if ((kind.equals("shovel") || kind.equals("paxel")) && face != EnumFacing.DOWN && world.isAirBlock(pos.up()) && state.getMaterial() == Material.GRASS) {
                if (!world.isRemote) { world.setBlockState(pos, path.contains("sculk") ? LegacyContent.block("sculk_grass_path_block").getDefaultState() : Blocks.GRASS_PATH.getDefaultState()); player.getHeldItem(hand).damageItem(1, player); }
                return EnumActionResult.SUCCESS;
            }
            if(kind.equals("paxel")&&face!=EnumFacing.DOWN&&world.isAirBlock(pos.up())&&(state.getBlock()==Blocks.GRASS||state.getBlock()==Blocks.DIRT||state.getBlock()==Blocks.GRASS_PATH)){
                if(!world.isRemote){world.setBlockState(pos,Blocks.FARMLAND.getDefaultState());player.getHeldItem(hand).damageItem(1,player);}return EnumActionResult.SUCCESS;
            }
            return EnumActionResult.PASS;
        }
    }
    /** The original arm items have explicit main hand attributes without sword sweeping. */
    public static final class Weapon extends Simple {
        Weapon(JsonObject d){super(d);}
        @Override public Multimap<String,AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot slot){return attributes(super.getItemAttributeModifiers(slot),slot,definition);}
        @Override public int getItemEnchantability(){return LegacyContent.integer(definition,"enchant",0);}
        @Override public boolean hitEntity(ItemStack stack,EntityLivingBase target,EntityLivingBase attacker){stack.damageItem(2,attacker);return true;}
        @Override public boolean onBlockDestroyed(ItemStack stack,World world,IBlockState state,BlockPos pos,EntityLivingBase entity){if(!world.isRemote)stack.damageItem(1,entity);return true;}
    }
    public static final class Sword extends ItemSword {
        private final JsonObject definition;
        Sword(JsonObject d){super(material(d));definition=d;}
        @Override public Multimap<String,AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot slot){return attributes(super.getItemAttributeModifiers(slot),slot,definition);}
        @Override public boolean getIsRepairable(ItemStack target,ItemStack repair){return repair.getItem()==LegacyContent.item(LegacyContent.text(definition,"repair","sculk_ingot"));}
        @Override public EnumRarity getRarity(ItemStack stack){return rarity(definition);}
        @SideOnly(Side.CLIENT) @Override public void addInformation(ItemStack stack,@Nullable World world,List<String> lines,ITooltipFlag flag){tooltips(definition,lines);}
    }
    public static class Hoe extends ItemHoe {
        private final JsonObject d;
        public Hoe(JsonObject d) { super(material(d)); this.d = d; }
        @Override public Multimap<String,AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot slot){return attributes(super.getItemAttributeModifiers(slot),slot,d);}
        @Override public float getDestroySpeed(ItemStack stack,IBlockState state){Material material=state.getMaterial();return material==Material.LEAVES||material==Material.PLANTS||material==Material.VINE||state.getBlock()==Blocks.HAY_BLOCK||state.getBlock()==Blocks.SPONGE?LegacyContent.decimal(d,"speed",1):1;}
        @Override public boolean getIsRepairable(ItemStack s, ItemStack r) { return r.getItem() == LegacyContent.item(LegacyContent.text(d, "repair", "sculk_ingot")); }
        @Override public EnumRarity getRarity(ItemStack stack) { return rarity(d); }
        @SideOnly(Side.CLIENT) @Override public void addInformation(ItemStack s, @Nullable World w, List<String> list, ITooltipFlag f) { tooltips(d, list); }
    }
    private static Item armor(JsonObject d) {
        String source = LegacyContent.text(d, "source", "").split("\\.")[0];
        ItemArmor.ArmorMaterial material = ARMOR.get(source);
        if (material == null) {
            JsonObject defense = d.getAsJsonObject("armor");
            material = EnumHelper.addArmorMaterial("AS_" + source.toUpperCase(Locale.ROOT), LegacyContent.text(d, "armorTexture", "sculks_of_arda:sculkerite"),
                    LegacyContent.integer(d, "armorFactor", 56), new int[]{defense.get("boots").getAsInt(), defense.get("leggings").getAsInt(), defense.get("chestplate").getAsInt(), defense.get("helmet").getAsInt()}, 30,
                    SoundEvents.ITEM_ARMOR_EQUIP_IRON, LegacyContent.decimal(d, "toughness", 4));
            ARMOR.put(source, material);
        }
        String slot = LegacyContent.text(d, "slot", "helmet");
        return new Armor(material, slot.equals("helmet") ? EntityEquipmentSlot.HEAD : slot.equals("chestplate") ? EntityEquipmentSlot.CHEST : slot.equals("leggings") ? EntityEquipmentSlot.LEGS : EntityEquipmentSlot.FEET, d);
    }
    public static class Armor extends ItemArmor {
        private final JsonObject d;
        public Armor(ArmorMaterial material, EntityEquipmentSlot slot, JsonObject d) { super(material, 0, slot); this.d = d; }
        @Override public boolean getIsRepairable(ItemStack s, ItemStack r) { return r.getItem() == LegacyContent.item("sculk_ingot"); }
        @Override public EnumRarity getRarity(ItemStack stack) { return rarity(d); }
        @Override public Multimap<String,AttributeModifier> getItemAttributeModifiers(EntityEquipmentSlot slot){
            Multimap<String,AttributeModifier> result=HashMultimap.create(super.getItemAttributeModifiers(slot));
            if(slot==armorType)result.put(SharedMonsterAttributes.KNOCKBACK_RESISTANCE.getName(),new AttributeModifier(UUID.nameUUIDFromBytes(("Arda armour "+slot.getName()).getBytes(java.nio.charset.StandardCharsets.UTF_8)),"Arda armour knockback resistance",LegacyContent.decimal(d,"knockbackResistance",.2F),0));
            return result;
        }
        @SideOnly(Side.CLIENT) @Override public void addInformation(ItemStack s, @Nullable World w, List<String> list, ITooltipFlag f) { tooltips(d, list); }
        @SideOnly(Side.CLIENT) @Override public net.minecraft.client.model.ModelBiped getArmorModel(EntityLivingBase entity,ItemStack stack,EntityEquipmentSlot slot,net.minecraft.client.model.ModelBiped original){return sculk.of.ixra.client.entity.LegacyArmorModels.getArmorModel(entity,stack,slot,original);}
    }
    public static class Food extends ItemFood {
        private final JsonObject d;
        public Food(JsonObject d) { super(LegacyContent.integer(d, "nutrition", 2), LegacyContent.decimal(d, "saturation", .1F), false); this.d = d; if (LegacyContent.text(d, "id", "").equals("sculk_resin_apple")) setAlwaysEdible(); }
        @Override protected void onFoodEaten(ItemStack stack, World world, EntityPlayer player) { if (!world.isRemote && LegacyContent.text(d, "id", "").equals("sculk_resin_apple")) player.addPotionEffect(new PotionEffect(MobEffects.HEALTH_BOOST, 460)); }
        @Override public EnumRarity getRarity(ItemStack stack) { return rarity(d); }
    }
    public static class Bow extends ItemBow {
        private final JsonObject d;
        public Bow(JsonObject d) { this.d = d; setMaxDamage(0); }
        @Override protected boolean isArrow(ItemStack stack) { return stack.getItem() == LegacyContent.item("sculk_arrow_item"); }
        @Override public boolean isEnchantable(ItemStack stack){return false;}
        @Override public int getItemEnchantability(){return 0;}
        private ItemStack ammo(EntityPlayer player){
            if(isArrow(player.getHeldItemOffhand()))return player.getHeldItemOffhand();
            if(isArrow(player.getHeldItemMainhand()))return player.getHeldItemMainhand();
            for(ItemStack stack:player.inventory.mainInventory)if(isArrow(stack))return stack;
            return ItemStack.EMPTY;
        }
        @Override public ActionResult<ItemStack> onItemRightClick(World world,EntityPlayer player,EnumHand hand){
            ItemStack held=player.getHeldItem(hand);boolean available=player.capabilities.isCreativeMode||!ammo(player).isEmpty();
            ActionResult<ItemStack> hook=net.minecraftforge.event.ForgeEventFactory.onArrowNock(held,world,player,hand,available);if(hook!=null)return hook;
            if(!available)return new ActionResult<>(EnumActionResult.FAIL,held);
            player.setActiveHand(hand);return new ActionResult<>(EnumActionResult.SUCCESS,held);
        }
        @Override public EnumRarity getRarity(ItemStack stack) { return rarity(d); }
        @Override public void onPlayerStoppedUsing(ItemStack stack, World world, EntityLivingBase living, int timeLeft) {
            if (!(living instanceof EntityPlayer)) return;
            EntityPlayer player = (EntityPlayer) living; ItemStack ammo = ammo(player);
            boolean free = player.capabilities.isCreativeMode;
            int charge = net.minecraftforge.event.ForgeEventFactory.onArrowLoose(stack, world, player, getMaxItemUseDuration(stack) - timeLeft, free || !ammo.isEmpty());
            if (charge < 0 || !free && ammo.isEmpty()) return;
            float power = getArrowVelocity(charge); if (power < .1F) return;
            if (!world.isRemote) {
                SculkArrowEntity arrow=SculkArrowEntity.shoot(world,player,power);
                if(free)arrow.pickupStatus=EntityArrow.PickupStatus.CREATIVE_ONLY;
                else {ammo.shrink(1);if(ammo.isEmpty())player.inventory.deleteStack(ammo);}
            }
        }
        @SideOnly(Side.CLIENT) @Override public void addInformation(ItemStack s, @Nullable World w, List<String> list, ITooltipFlag f) { tooltips(d, list); }
    }
    private static void hammer(World world,BlockPos origin,net.minecraft.entity.player.EntityPlayerMP player){
        for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
            if(i==0&&j==0)continue;
            BlockPos pos=Math.abs(player.rotationPitch)>40?origin.add(i,0,j):player.getHorizontalFacing().getAxis()==EnumFacing.Axis.Z?origin.add(i,j,0):origin.add(0,j,i);
            if(!world.isBlockLoaded(pos)||!player.canPlayerEdit(pos,EnumFacing.UP,player.getHeldItemMainhand()))continue;
            IBlockState state=world.getBlockState(pos);Block block=state.getBlock();
            if(state.getBlockHardness(world,pos)<0||!("pickaxe".equals(block.getHarvestTool(state))||state.getMaterial()==Material.ROCK||state.getMaterial()==Material.IRON||state.getMaterial()==Material.ANVIL))continue;
            if(net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(world,player.interactionManager.getGameType(),player,pos)<0)continue;
            net.minecraft.tileentity.TileEntity tile=world.getTileEntity(pos);
            boolean harvest=block.canHarvestBlock(world,pos,player);ItemStack tool=player.getHeldItemMainhand().copy();
            if(block.removedByPlayer(state,world,pos,player,harvest)){
                block.onPlayerDestroy(world,pos,state);
                if(harvest)block.harvestBlock(world,player,pos,state,tile,tool);
            }
        }
    }
}
