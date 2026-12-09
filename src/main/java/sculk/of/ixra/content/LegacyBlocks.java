package sculk.of.ixra.content;

import com.google.gson.*;
import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.*;
import net.minecraft.block.state.*;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.*;
import net.minecraft.item.*;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import sculk.of.ixra.SculksOfArdaMod;

import javax.annotation.Nullable;
import java.util.*;

/** Legacy block implementations retain the upstream state names wherever metadata permits. */
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID)
public final class LegacyBlocks {
    private LegacyBlocks() {}
    /** Each source wall is a separate material, without vanilla's mossy item variant. */
    public static class Wall extends BlockWall {
        public Wall(Material material) { super(new Block(material)); }
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) {
            items.add(new ItemStack(this));
        }
    }
    // These source block classes explicitly implement canSustainPlant with
    // TriState.TRUE. Similar names (including no_tree_spawning) confer no support.
    private static final Set<String> SOURCE_PLANT_SOILS = new HashSet<>(Arrays.asList(
            "sculk_grass_block", "mycelium_sculk_grass", "soul_sculk_grass", "sculk_moss_block", "wisterya_sculk_grass",
            "radioactive_sculk", "radioactive_sculk_grass_block", "ancient_sand", "sculk_eye_block", "sculk_grass_path_block"));
    public static boolean isSourcePlantSoil(Block block) {
        ResourceLocation id = block.getRegistryName();
        return id != null && id.getNamespace().equals("sculks_of_arda") && SOURCE_PLANT_SOILS.contains(id.getPath());
    }
    public static Material material(JsonObject d) {
        String name = LegacyContent.text(d, "id", "");
        String base = LegacyContent.text(d, "base", "");
        if (base.equals("FlowerBlock") || base.equals("DoublePlantBlock")) return Material.PLANTS;
        if (base.equals("LeavesBlock")) return Material.LEAVES;
        if (name.contains("glass") || name.contains("crystal")) return Material.GLASS;
        if (name.contains("sculk_air")) return Material.AIR;
        if (name.contains("sand")) return Material.SAND;
        if (name.contains("wood") || name.contains("planks") || name.contains("log") || name.contains("balsa") || name.contains("birch") || name.startsWith("wisterya_") && !name.contains("rock")) return Material.WOOD;
        if (name.contains("grass") || name.contains("moss")) return Material.GRASS;
        if (name.contains("resin")) return Material.CLAY;
        return Material.ROCK;
    }
    private static float[] beaconColor(JsonObject definition) {
        if (definition == null || !definition.has("beaconRgb")) return null;
        int color = definition.get("beaconRgb").getAsInt();
        return new float[]{(color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F};
    }

    public static class Stateful extends Block {
        private static final ThreadLocal<JsonObject> CONSTRUCTING = new ThreadLocal<>();
        protected final JsonObject definition;
        protected final String name;
        private static Material prepare(JsonObject d) { CONSTRUCTING.set(d); return material(d); }
        public Stateful(JsonObject d) {
            super(prepare(d)); definition = d; name = LegacyContent.text(d, "id", ""); CONSTRUCTING.remove();
            IBlockState state = blockState.getBaseState();
            for (IProperty<?> prop : state.getPropertyKeys()) {
                if (prop.getName().equals("axis")) state = set(state, prop, "y");
                if (prop.getName().equals("facing")) state = set(state, prop, "north");
                if (prop.getName().equals("waterlogged")) state = set(state, prop, "false");
            }
            setDefaultState(state);
            if (LegacyContent.flag(d, "transparent") || name.contains("sculk_air")) setLightOpacity(0);
            setTickRandomly(name.equals("powered_sculk_air") || name.equals("replace_sculk_air"));
        }
        @Override protected BlockStateContainer createBlockState() {
            JsonObject d = CONSTRUCTING.get(); List<IProperty<?>> props = new ArrayList<>();
            if (d != null) for (Map.Entry<String, JsonElement> entry : d.getAsJsonObject("props").entrySet()) {
                switch (entry.getKey()) {
                    case "axis": props.add(BlockRotatedPillar.AXIS); break;
                    case "facing": props.add(entry.getValue().getAsJsonArray().size() == 6 ? BlockDirectional.FACING : BlockHorizontal.FACING); break;
                    case "blockstate": props.add(PropertyInteger.create("blockstate", 0, 1)); break;
                    case "waterlogged": props.add(LegacyWaterlogging.WATERLOGGED); break;
                    default: throw new IllegalStateException("Unmapped upstream property " + entry.getKey());
                }
            }
            return new BlockStateContainer(this, props.toArray(new IProperty<?>[0]));
        }
        @SuppressWarnings({"rawtypes", "unchecked"})
        public static IBlockState set(IBlockState state, IProperty prop, String value) {
            com.google.common.base.Optional parsed = prop.parseValue(value);
            return parsed.isPresent() ? state.withProperty(prop, (Comparable) parsed.get()) : state;
        }
        @Override public IBlockState getStateFromMeta(int meta) {
            IBlockState state = getDefaultState();
            for (IProperty<?> prop : state.getPropertyKeys()) {
                List<?> values = new ArrayList<>(prop.getAllowedValues());
                state = set(state, prop, valueName(prop, values.get(Math.floorMod(meta, values.size())))); meta /= values.size();
            }
            return state;
        }
        @SuppressWarnings({"rawtypes", "unchecked"}) private static String valueName(IProperty prop, Object value) { return prop.getName((Comparable) value); }
        @Override public int getMetaFromState(IBlockState state) {
            int meta = 0, factor = 1;
            for (IProperty<?> prop : state.getPropertyKeys()) {
                List<?> values = new ArrayList<>(prop.getAllowedValues());
                meta += values.indexOf(state.getValue(prop)) * factor; factor *= values.size();
            }
            return meta;
        }
        @Override public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            IBlockState state = getDefaultState();
            for (IProperty<?> prop : state.getPropertyKeys()) {
                if (prop.getName().equals("axis")) state = set(state, prop, face.getAxis().getName());
                if (prop.getName().equals("facing")) state = set(state, prop, (prop.getAllowedValues().size() == 6 ? EnumFacing.getDirectionFromEntityLiving(pos, placer) : placer.getHorizontalFacing().getOpposite()).getName());
            }
            return state;
        }
        @Override public IBlockState withRotation(IBlockState state, Rotation rotation) {
            for (IProperty<?> prop : state.getPropertyKeys()) {
                if (prop.getName().equals("facing")) state = set(state, prop, rotation.rotate(EnumFacing.byName(state.getValue(prop).toString())).getName());
                if (prop.getName().equals("axis") && (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90)) {
                    String axis = state.getValue(prop).toString();
                    if (axis.equals("x")) state = set(state, prop, "z"); else if (axis.equals("z")) state = set(state, prop, "x");
                }
            }
            return state;
        }
        @Override public IBlockState withMirror(IBlockState state, Mirror mirror) {
            for (IProperty<?> prop : state.getPropertyKeys()) if (prop.getName().equals("facing"))
                state = set(state, prop, mirror.mirror(EnumFacing.byName(state.getValue(prop).toString())).getName());
            return state;
        }
        @Override public int damageDropped(IBlockState state) { return 0; }
        @Override public boolean isOpaqueCube(IBlockState state) { return definition == null || !LegacyContent.flag(definition, "transparent") && !LegacyContent.flag(definition, "noCollision") && !name.contains("sculk_air"); }
        @Override public boolean isFullCube(IBlockState state) { return definition == null || !LegacyContent.flag(definition, "noCollision") && !name.contains("sculk_air") && getBoundingBox(state, null, BlockPos.ORIGIN).equals(FULL_BLOCK_AABB); }
        @Override public boolean isAir(IBlockState state, IBlockAccess world, BlockPos pos) { return name != null && name.contains("sculk_air"); }
        @Override public boolean isWood(IBlockAccess world, BlockPos pos) { return name != null && (name.contains("log") || name.contains("wood")); }
        @Override public boolean isLadder(IBlockState state, IBlockAccess world, BlockPos pos, EntityLivingBase entity) { return definition != null && LegacyContent.flag(definition, "isLadder"); }
        @Override public float getEnchantPowerBonus(World world, BlockPos pos) { return definition == null ? 0F : LegacyContent.decimal(definition, "enchantPower", 0F); }
        @Override public float[] getBeaconColorMultiplier(IBlockState state, World world, BlockPos pos, BlockPos beaconPos) { return beaconColor(definition); }
        @Override public void onBlockClicked(World world, BlockPos pos, EntityPlayer player) {
            if (name.equals("sculk_cactus")) sculk.of.ixra.world.LegacyEnvironment.collide(world, pos, name, player);
        }
        @Override public boolean canSustainLeaves(IBlockState state, IBlockAccess world, BlockPos pos) { return isWood(world, pos); }
        @Override public boolean canSustainPlant(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing direction, net.minecraftforge.common.IPlantable plant) {
            return direction == EnumFacing.UP && (isSourcePlantSoil(this) || super.canSustainPlant(state, world, pos, direction, plant));
        }
        @Override public EnumBlockRenderType getRenderType(IBlockState state) { return name != null && name.contains("sculk_air") ? EnumBlockRenderType.INVISIBLE : EnumBlockRenderType.MODEL; }
        @Override public BlockRenderLayer getRenderLayer() { return name != null && name.contains("glass") ? BlockRenderLayer.TRANSLUCENT : definition != null && LegacyContent.flag(definition, "transparent") ? BlockRenderLayer.CUTOUT : BlockRenderLayer.SOLID; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            if (definition == null || !definition.has("box")) return FULL_BLOCK_AABB;
            JsonArray b = definition.getAsJsonArray("box");
            if (definition.has("stateBoxes")) for (IProperty<?> property : state.getPropertyKeys()) {
                if (property.getName().equals(definition.get("shapeProperty").getAsString())) {
                    JsonElement shape = definition.getAsJsonObject("stateBoxes").get(state.getValue(property).toString());
                    if (shape != null) b = shape.getAsJsonArray();
                }
            }
            return new AxisAlignedBB(b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble(), b.get(3).getAsDouble(), b.get(4).getAsDouble(), b.get(5).getAsDouble());
        }
        @Nullable @Override public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return LegacyContent.flag(definition, "noCollision") || name.contains("sculk_air") ? NULL_AABB : getBoundingBox(state, world, pos); }
        @Override public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float x, float y, float z) {
            if (name.contains("crafting_table")) { if (!world.isRemote) player.displayGui(LegacyWorkbenches.provider(world, pos)); return true; }
            if (name.endsWith("spawner") && !name.equals("sculk_mob_spawner")) { if (!world.isRemote) awaken(world, pos, player, name); return true; }
            return false;
        }
        @Override public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
            if (name.contains("sensor")) world.scheduleUpdate(pos, this, 4);
            else if (name.equals("sculk_mob_spawner")) world.scheduleUpdate(pos, this, 1);
            else if (name.equals("powered_sculk_air_not_tick_limit")) world.scheduleUpdate(pos, this, 10);
            else if (name.equals("replace_sculk_air_no_tick_limit")) world.scheduleUpdate(pos, this, 20);
        }
        @Override public boolean canProvidePower(IBlockState state) { return name.startsWith("powered_sculk_air") || name.startsWith("replace_sculk_air"); }
        @Override public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing face) { return canProvidePower(state) ? 15 : 0; }
        @Override public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) { return canProvidePower(state); }
        @Override public void neighborChanged(IBlockState state, World world, BlockPos pos, Block neighbor, BlockPos from) {
            if (!world.isRemote && (name.startsWith("replace_sculk_air") || (name.startsWith("powered_sculk_air") || name.equals("sculk_mob_spawner")) && world.isBlockPowered(pos)))
                sculk.of.ixra.world.LegacyEnvironment.tick(world, pos, state, name);
        }
        @Override public boolean hasTileEntity(IBlockState state) { return name != null && name.endsWith("spawner"); }
        @Override public TileEntity createTileEntity(World world, IBlockState state) { return hasTileEntity(state) ? sculk.of.ixra.world.LegacyEnvironment.spawnerTile(name) : null; }
        @Override public boolean hasComparatorInputOverride(IBlockState state) { return name.endsWith("spawner"); }
        @Override public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            TileEntity tile = world.getTileEntity(pos);
            return tile instanceof net.minecraft.inventory.IInventory ? net.minecraft.inventory.Container.calcRedstoneFromInventory((net.minecraft.inventory.IInventory) tile) : 0;
        }
        @Override public void breakBlock(World world, BlockPos pos, IBlockState state) {
            if (name.endsWith("spawner")) {
                TileEntity tile = world.getTileEntity(pos);
                if (tile instanceof net.minecraft.inventory.IInventory) net.minecraft.inventory.InventoryHelper.dropInventoryItems(world, pos, (net.minecraft.inventory.IInventory) tile);
                world.removeTileEntity(pos);
                world.updateComparatorOutputLevel(pos, this);
            }
            super.breakBlock(world, pos, state);
        }
        @Override public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
            sculk.of.ixra.world.LegacyEnvironment.tick(world, pos, state, name);
        }
        @Override public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
            sculk.of.ixra.world.LegacyEnvironment.collide(world, pos, name, entity);
        }
        @Override public void onEntityWalk(World world, BlockPos pos, Entity entity) { sculk.of.ixra.world.LegacyEnvironment.walk(world, pos, name, entity); }
        @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
        @Override public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
            if (name.equals("advanced_furnace") || name.equals("advanced_furnace_on")) sculk.of.ixra.world.SculkAtmosphere.furnace(world, pos, state, random);
        }
    }

    public static class Stairs extends BlockStairs {
        public Stairs(Material material) { super(new Block(material).getDefaultState()); useNeighborBrightness = true; }
        @Override public float getExplosionResistance(Entity exploder) { return blockResistance / 5F; }
    }
    public static class Door extends BlockDoor { public Door(Material material) { super(material); } @Override public Item getItemDropped(IBlockState state, Random r, int fortune) { return state.getValue(HALF) == EnumDoorHalf.UPPER ? Items.AIR : Item.getItemFromBlock(this); } }
    public static class Trapdoor extends BlockTrapDoor { public Trapdoor(Material material) { super(material); } }
    public static class Plate extends BlockPressurePlate { public Plate(Material material) { super(material, Sensitivity.EVERYTHING); } }

    public static class Slab extends Block {
        public static final PropertyEnum<SlabType> TYPE = PropertyEnum.create("type", SlabType.class);
        public Slab(Material material) { super(material); setDefaultState(blockState.getBaseState().withProperty(TYPE, SlabType.BOTTOM).withProperty(LegacyWaterlogging.WATERLOGGED, false)); useNeighborBrightness = true; }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, TYPE, LegacyWaterlogging.WATERLOGGED); }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(TYPE, SlabType.values()[(meta & 3) % 3]).withProperty(LegacyWaterlogging.WATERLOGGED, (meta & 4) != 0 && (meta & 3) % 3 != 2); }
        @Override public int getMetaFromState(IBlockState state) { return state.getValue(TYPE).ordinal() | (state.getValue(TYPE) != SlabType.DOUBLE && state.getValue(LegacyWaterlogging.WATERLOGGED) ? 4 : 0); }
        @Override public int damageDropped(IBlockState state) { return 0; }
        @Override public int quantityDropped(IBlockState state, int fortune, Random random) { return state.getValue(TYPE) == SlabType.DOUBLE ? 2 : 1; }
        @Override public boolean isOpaqueCube(IBlockState state) { return state.getValue(TYPE) == SlabType.DOUBLE; }
        @Override public boolean isFullCube(IBlockState state) { return isOpaqueCube(state); }
        @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return state.getValue(TYPE) == SlabType.DOUBLE ? FULL_BLOCK_AABB : state.getValue(TYPE) == SlabType.TOP ? new AxisAlignedBB(0, .5, 0, 1, 1, 1) : new AxisAlignedBB(0, 0, 0, 1, .5, 1);
        }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
            return state.getValue(TYPE) == SlabType.DOUBLE || face == EnumFacing.UP && state.getValue(TYPE) == SlabType.TOP || face == EnumFacing.DOWN && state.getValue(TYPE) == SlabType.BOTTOM ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }
        @Override public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing face, float x, float y, float z, int meta, EntityLivingBase entity, EnumHand hand) { return getDefaultState().withProperty(TYPE, face == EnumFacing.DOWN || face != EnumFacing.UP && y > .5 ? SlabType.TOP : SlabType.BOTTOM).withProperty(LegacyWaterlogging.WATERLOGGED, w.getBlockState(p).getMaterial() == Material.WATER); }
    }
    public enum SlabType implements IStringSerializable { BOTTOM, TOP, DOUBLE; public String getName() { return name().toLowerCase(Locale.ROOT); } }
    public static class SlabItem extends ItemBlock {
        public SlabItem(Slab block) { super(block); }
        @Override public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing face, float x, float y, float z) {
            ItemStack stack = player.getHeldItem(hand); IBlockState state = world.getBlockState(pos);
            if (state.getBlock() == block && (face == EnumFacing.UP && state.getValue(Slab.TYPE) == SlabType.BOTTOM || face == EnumFacing.DOWN && state.getValue(Slab.TYPE) == SlabType.TOP)) return merge(player, world, pos, hand);
            BlockPos adjacent = pos.offset(face); state = world.getBlockState(adjacent);
            if (state.getBlock() == block && state.getValue(Slab.TYPE) != SlabType.DOUBLE) return merge(player, world, adjacent, hand);
            return super.onItemUse(player, world, pos, hand, face, x, y, z);
        }
        private EnumActionResult merge(EntityPlayer player, World world, BlockPos pos, EnumHand hand) {
            if (!player.canPlayerEdit(pos, EnumFacing.UP, player.getHeldItem(hand))) return EnumActionResult.FAIL;
            if (!world.checkNoEntityCollision(FULL_BOX.offset(pos))) return EnumActionResult.FAIL;
            if (!world.isRemote) { world.setBlockState(pos, block.getDefaultState().withProperty(Slab.TYPE, SlabType.DOUBLE), 3); if (!player.capabilities.isCreativeMode) player.getHeldItem(hand).shrink(1); }
            world.playSound(player, pos, block.getSoundType().getPlaceSound(), SoundCategory.BLOCKS, 1, 1);
            return EnumActionResult.SUCCESS;
        }
        private static final AxisAlignedBB FULL_BOX = new AxisAlignedBB(0, 0, 0, 1, 1, 1);
    }
    public static class Plant extends BlockBush {
        private final JsonObject definition;
        public Plant(JsonObject d) { super(Material.PLANTS); definition = d; }
        @Override public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
            if (world.isRemote) return;
            String id = LegacyContent.text(definition, "id", "");
            String target = id.equals("sculk_spawn_p") ? "farmers_future_delight:sculk_sensor"
                    : id.equals("soul_sculk_spawn_p") ? "soul_sculk_sensor" : id.equals("radioactive_sculk_spawn_p") ? "radioactive_sculk_sensor" : null;
            if (target != null) world.setBlockState(pos, LegacyContent.block(target).getDefaultState(), 3);
            else super.updateTick(world, pos, state, random);
        }
        @Override protected boolean canSustainBush(IBlockState state) { return supports(definition, state); }
        @Override public boolean canPlaceBlockAt(World world, BlockPos pos) { return world.getBlockState(pos).getBlock().isReplaceable(world, pos) && canSustainBush(world.getBlockState(pos.down())); }
        @Override public boolean canBlockStay(World world, BlockPos pos, IBlockState state) { return canSustainBush(world.getBlockState(pos.down())); }
        @Override public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            if (!definition.has("box")) return new AxisAlignedBB(.1, 0, .1, .9, .8, .9);
            JsonArray b = definition.getAsJsonArray("box"); return new AxisAlignedBB(b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble(), b.get(3).getAsDouble(), b.get(4).getAsDouble(), b.get(5).getAsDouble());
        }
        @Override public Block.EnumOffsetType getOffsetType() { return definition == null ? Block.EnumOffsetType.NONE : Block.EnumOffsetType.valueOf(LegacyContent.text(definition, "offset", "NONE")); }
    }
    public static class DoublePlant extends BlockDoublePlant {
        private final JsonObject definition;
        public DoublePlant(JsonObject definition) { this.definition = definition; }
        @Override protected boolean canSustainBush(IBlockState state) { return supports(definition, state); }
        @Override public boolean canPlaceBlockAt(World world, BlockPos pos) { return world.getBlockState(pos).getBlock().isReplaceable(world, pos) && world.isAirBlock(pos.up()) && canSustainBush(world.getBlockState(pos.down())); }
        @Override public boolean canBlockStay(World world, BlockPos pos, IBlockState state) {
            if (state.getBlock() != this) return canSustainBush(world.getBlockState(pos.down()));
            if (state.getValue(HALF) == EnumBlockHalf.UPPER) { IBlockState below = world.getBlockState(pos.down()); return below.getBlock() == this && below.getValue(HALF) == EnumBlockHalf.LOWER; }
            return world.getBlockState(pos.up()).getBlock() == this && canSustainBush(world.getBlockState(pos.down()));
        }
        @Override public Item getItemDropped(IBlockState state, Random rand, int fortune) { return state.getValue(HALF) == EnumBlockHalf.UPPER ? Items.AIR : Item.getItemFromBlock(this); }
        @Override public int damageDropped(IBlockState state) { return 0; }
        @Override public ItemStack getItem(World w, BlockPos p, IBlockState s) { return new ItemStack(this); }
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) { items.add(new ItemStack(this)); }
        @Override public void grow(World w, Random r, BlockPos p, IBlockState s) { spawnAsEntity(w, p, new ItemStack(this)); }
        @Override public Block.EnumOffsetType getOffsetType() { return definition == null ? Block.EnumOffsetType.NONE : Block.EnumOffsetType.valueOf(LegacyContent.text(definition, "offset", "NONE")); }
    }
    private static boolean supports(JsonObject definition, IBlockState state) {
        if (definition == null || !definition.has("supports")) return false;
        for (JsonElement support : definition.getAsJsonArray("supports")) if (state.getBlock() == LegacyContent.block(support.getAsString())) return true;
        return false;
    }
    public static class DoublePlantItem extends ItemBlock {
        public DoublePlantItem(Block block) { super(block); }
        @Override public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand h, EnumFacing face, float x, float y, float z) {
            BlockPos target = w.getBlockState(pos).getBlock().isReplaceable(w, pos) ? pos : pos.offset(face);
            if (!w.isAirBlock(target.up()) || !p.canPlayerEdit(target.up(), face, p.getHeldItem(h))) return EnumActionResult.FAIL;
            return super.onItemUse(p, w, pos, h, face, x, y, z);
        }
    }
    public static class Leaves extends BlockLeaves {
        private final JsonObject definition;
        public Leaves(JsonObject d) { definition = d; setDefaultState(blockState.getBaseState().withProperty(DECAYABLE, true).withProperty(CHECK_DECAY, false)); setLightOpacity(1); }
        @Override public boolean canCreatureSpawn(IBlockState state, IBlockAccess world, BlockPos pos,
                                                   EntityLiving.SpawnPlacementType type) {
            return false;
        }
        @Override public boolean isLadder(IBlockState state, IBlockAccess world, BlockPos pos, EntityLivingBase entity) { return definition != null && LegacyContent.flag(definition, "isLadder"); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, DECAYABLE, CHECK_DECAY); }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(DECAYABLE, (meta & 4) == 0).withProperty(CHECK_DECAY, (meta & 8) != 0); }
        @Override public int getMetaFromState(IBlockState s) { return (s.getValue(DECAYABLE) ? 0 : 4) | (s.getValue(CHECK_DECAY) ? 8 : 0); }
        @Override public BlockPlanks.EnumType getWoodType(int meta) { return BlockPlanks.EnumType.OAK; }
        @Override public Item getItemDropped(IBlockState s, Random r, int f) { return Items.AIR; }
        @Override public boolean isShearable(ItemStack item, IBlockAccess world, BlockPos pos) { return true; }
        @Override public List<ItemStack> onSheared(ItemStack item, IBlockAccess world, BlockPos pos, int fortune) { return Collections.singletonList(new ItemStack(this)); }
        @Override public int damageDropped(IBlockState state) { return 0; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT_MIPPED; }
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) { items.add(new ItemStack(this)); }
    }
    public static class Falling extends BlockFalling {
        private final JsonObject definition;
        public Falling(JsonObject d) { super(material(d)); definition = d; }
        @Override public boolean isLadder(IBlockState state, IBlockAccess world, BlockPos pos, EntityLivingBase entity) { return definition != null && LegacyContent.flag(definition, "isLadder"); }
        @Override public float[] getBeaconColorMultiplier(IBlockState state, World world, BlockPos pos, BlockPos beaconPos) { return beaconColor(definition); }
    }
    /** Converts legacy attachment directions to the upstream face/facing states without extra metadata. */
    public static class Button extends BlockButton {
        public static final PropertyEnum<Attachment> FACE = PropertyEnum.create("face", Attachment.class);
        public Button(boolean wooden) { super(wooden); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POWERED, FACE); }
        @Override public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) { return state.withProperty(FACE, state.getValue(FACING) == EnumFacing.UP ? Attachment.FLOOR : state.getValue(FACING) == EnumFacing.DOWN ? Attachment.CEILING : Attachment.WALL); }
        @Override protected void playClickSound(@Nullable EntityPlayer player, World w, BlockPos p) { w.playSound(player, p, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, .3F, .6F); }
        @Override protected void playReleaseSound(World w, BlockPos p) { w.playSound(null, p, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_OFF, SoundCategory.BLOCKS, .3F, .5F); }
    }
    public enum Attachment implements IStringSerializable { FLOOR, WALL, CEILING; public String getName() { return name().toLowerCase(Locale.ROOT); } }

    private static final Map<World, List<Awakening>> AWAKENINGS = new WeakHashMap<>();
    private static void awaken(World world, BlockPos pos, EntityPlayer player, String name) {
        for (int y = -1; y <= 1; y++) world.setBlockToAir(pos.up(y));
        AWAKENINGS.computeIfAbsent(world, key -> new ArrayList<>()).add(new Awakening(pos, player.getUniqueID(), name, world.getTotalWorldTime() + 300));
    }
    @SubscribeEvent public static void worldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) return;
        List<Awakening> pending = AWAKENINGS.get(event.world); if (pending == null) return;
        for (Iterator<Awakening> it = pending.iterator(); it.hasNext();) {
            Awakening a = it.next(); long left = a.when - event.world.getTotalWorldTime();
            EntityPlayer player = event.world.getPlayerEntityByUUID(a.player);
            if (left > 0) { if (left % 20 == 0 && player != null) player.sendStatusMessage(new net.minecraft.util.text.TextComponentString("§b§lCritical Awakening: " + left / 20 + "s"), true); continue; }
            String mob = a.block.equals("sculk_golem_spawner") ? "sculk_boss_1_t" : a.block.equals("radioactive_warden_spawner") ? "radioactive_warden" : a.block.equals("shadow_hunter_spawner") ? "shadow_hunter" : new String[]{"sculk_skeleton", "sculk_creaking", "agile_slime"}[event.world.rand.nextInt(3)];
            spawn(event.world, a.pos, mob); if (mob.equals("sculk_skeleton")) spawn(event.world, a.pos.east(), "sculk_fox");
            if (player != null) player.sendStatusMessage(new net.minecraft.util.text.TextComponentString("§3§lBOSS AWAKENED!"), true);
            event.world.playSound(null, a.pos, SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.BLOCKS, 1, 1); it.remove();
        }
    }
    private static void spawn(World world, BlockPos pos, String id) {
        Entity entity = EntityList.createEntityByIDFromName(LegacyContent.id(id), world);
        if (entity == null) throw new IllegalStateException("Missing AS entity " + id);
        entity.setLocationAndAngles(pos.getX() + .5, pos.getY(), pos.getZ() + .5, world.rand.nextFloat() * 360, 0);
        if (entity instanceof EntityLiving) ((EntityLiving) entity).onInitialSpawn(world.getDifficultyForLocation(pos), null);
        world.spawnEntity(entity);
    }
    @SubscribeEvent public static void unload(WorldEvent.Unload event) { AWAKENINGS.remove(event.getWorld()); }
    private static final class Awakening {
        final BlockPos pos; final UUID player; final String block; final long when;
        Awakening(BlockPos pos, UUID player, String block, long when) { this.pos = pos; this.player = player; this.block = block; this.when = when; }
    }
}
