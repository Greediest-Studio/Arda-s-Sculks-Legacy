package sculk.of.ixra.world;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.EnumDifficulty;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import sculk.of.ixra.content.LegacyBlocks;
import sculk.of.ixra.content.LegacyContent;

/** Server-side equivalents of the upstream environmental block procedures. */
@Mod.EventBusSubscriber(modid = "sculks_of_arda")
public final class LegacyEnvironment {
    private static final Map<World, List<Delayed>> DELAYED = new WeakHashMap<>();
    private static final ThreadLocal<Set<String>> ACTIVE = ThreadLocal.withInitial(HashSet::new);
    private LegacyEnvironment() { }
    public static void registerTiles() {
        GameRegistry.registerTileEntity(MobSpawnerTile.class, LegacyContent.id("sculk_mob_spawner"));
        GameRegistry.registerTileEntity(GolemSpawnerTile.class, LegacyContent.id("sculk_golem_spawner"));
        GameRegistry.registerTileEntity(RadioactiveSpawnerTile.class, LegacyContent.id("radioactive_warden_spawner"));
        GameRegistry.registerTileEntity(ShadowSpawnerTile.class, LegacyContent.id("shadow_hunter_spawner"));
    }
    public static TileEntity spawnerTile(String name) {
        return name.equals("sculk_mob_spawner") ? new MobSpawnerTile() : name.equals("sculk_golem_spawner") ? new GolemSpawnerTile()
                : name.equals("radioactive_warden_spawner") ? new RadioactiveSpawnerTile() : new ShadowSpawnerTile();
    }
    private static void later(World world, int ticks, Runnable action) {
        DELAYED.computeIfAbsent(world, ignored -> new ArrayList<>()).add(new Delayed(world.getTotalWorldTime() + ticks, action));
    }
    public static void tick(World world, BlockPos pos, IBlockState state, String name) {
        if (world.isRemote) return;
        String key = System.identityHashCode(world) + ":" + pos.toLong();
        if (!ACTIVE.get().add(key)) return;
        try { tickNow(world, pos, state, name); }
        finally { ACTIVE.get().remove(key); }
    }
    private static void tickNow(World world, BlockPos pos, IBlockState state, String name) {
        if (name.equals("sculk_mob_spawner")) {
            mobSpawner(world, pos);
            if (world.getBlockState(pos).getBlock() == state.getBlock()) world.scheduleUpdate(pos, state.getBlock(), 1);
        } else if (name.endsWith("sculk_sensor")) {
            boolean radioactive = name.startsWith("radioactive");
            EntityPlayer nearby = nearest(world, pos, 5D);
            if (radioactive && nearby != null && (nearby.getHealth() == 8F || nearby.isPotionActive(MobEffects.POISON))) {
                world.scheduleUpdate(pos, state.getBlock(), 4);
                return;
            }
            if (nearby != null) {
                setSensor(world, pos, 1);
                nearby.addPotionEffect(new PotionEffect(radioactive ? MobEffects.POISON : MobEffects.SLOWNESS, 70, 1, false, false));
            }
            EntityPlayer distant = nearest(world, pos, 37.5D);
            if ((distant == null || !distant.isPotionActive(radioactive ? MobEffects.POISON : MobEffects.SLOWNESS))
                    && !world.getEntitiesWithinAABB(Entity.class, centered(pos, 37.5D), entity -> true).isEmpty())
                later(world, 1, () -> { if (world.isBlockLoaded(pos) && world.getBlockState(pos).getBlock() == state.getBlock()) setSensor(world, pos, 0); });
            world.scheduleUpdate(pos, state.getBlock(), 4);
        } else if (name.startsWith("powered_sculk_air")) {
            world.setBlockToAir(pos);
            later(world, 20, () -> world.setBlockState(pos, LegacyContent.block("powered_sculk_air_not_tick_limit").getDefaultState(), 3));
        } else if (name.startsWith("replace_sculk_air")) {
            Block below = world.getBlockState(pos.down()).getBlock();
            if (below == Blocks.AIR || below == LegacyContent.block("sacred_obsidian_stone")
                    || below == WorldData.state("minecraft:deepslate_tiles").getBlock()) {
                for (int y = 1; y <= 7; y++) world.setBlockToAir(pos.up(y));
                if (WorldData.validHeight(world, pos.getY() + 8))
                    world.setBlockState(pos.up(8), LegacyContent.block("replace_sculk_air_no_tick_limit").getDefaultState(), 3);
                later(world, 20, () -> world.setBlockToAir(pos));
            }
            if (name.equals("replace_sculk_air_no_tick_limit")) world.scheduleUpdate(pos, state.getBlock(), 20);
        }
    }
    private static void mobSpawner(World world, BlockPos pos) {
        if (world.getDifficulty() == EnumDifficulty.PEACEFUL) return;
        int group = world.rand.nextInt(5) == 1 ? 0 : world.rand.nextInt(5) == 1 ? 1 : world.rand.nextInt(5) == 1 ? 2 : -1;
        if (group < 0 || nearest(world, pos, 9D) == null) return;
        TileEntity tile = world.getTileEntity(pos);
        if (tile != null && tile.getTileData().getBoolean("boss")) return;
        if (tile != null) { tile.getTileData().setBoolean("boss", true); tile.markDirty(); }
        String[][] groups = {{"sculk_skeleton", "sculk_skeleton", "sculk_fox"}, {"sculk_creaking", "sculk_creaking"},
                {"agile_slime", "agile_slime", "sculk_fox", "sculk_skeleton"}};
        for (String id : groups[group]) {
            Entity entity = EntityList.createEntityByIDFromName(LegacyContent.id(id), world);
            if (entity == null) throw new IllegalStateException("Missing summoned AS entity " + id);
            entity.setLocationAndAngles(pos.getX() + .5D, pos.getY(), pos.getZ() + .5D, world.rand.nextFloat() * 360F, 0F);
            if (entity instanceof EntityLiving) ((EntityLiving) entity).onInitialSpawn(world.getDifficultyForLocation(pos), null);
            entity.motionX = entity.motionY = entity.motionZ = 0D;
            world.spawnEntity(entity);
        }
        world.setBlockToAir(pos);
        world.setBlockToAir(pos.up());
        world.setBlockToAir(pos.down());
    }
    private static AxisAlignedBB centered(BlockPos pos, double radius) {
        return new AxisAlignedBB(pos.getX() - radius, pos.getY() - radius, pos.getZ() - radius,
                pos.getX() + radius, pos.getY() + radius, pos.getZ() + radius);
    }
    private static EntityPlayer nearest(World world, BlockPos pos, double radius) {
        EntityPlayer selected = null;
        double distance = Double.MAX_VALUE;
        for (EntityPlayer player : world.getEntitiesWithinAABB(EntityPlayer.class, centered(pos, radius), entity -> true)) {
            double candidate = player.getDistanceSq(pos.getX(), pos.getY(), pos.getZ());
            if (candidate < distance) { distance = candidate; selected = player; }
        }
        return selected;
    }
    private static void setSensor(World world, BlockPos pos, int value) {
        IBlockState state = world.getBlockState(pos);
        for (IProperty<?> property : state.getPropertyKeys()) if (property.getName().equals("blockstate"))
            world.setBlockState(pos, LegacyBlocks.Stateful.set(state, property, Integer.toString(value)), 3);
    }
    public static void collide(World world, BlockPos pos, String name, Entity entity) {
        if (!world.isRemote && name.equals("sculk_cactus")) entity.attackEntityFrom(DamageSource.GENERIC, 1F);
    }
    public static void walk(World world, BlockPos pos, String name, Entity entity) {
        if (world.isRemote) return;
        if (name.equals("sculk_cactus") || name.equals("ancient_magma")) entity.attackEntityFrom(DamageSource.GENERIC, 1F);
        if (name.equals("sacred_obsidian_thorns") || name.equals("thorny_deepslate_bricks")) entity.attackEntityFrom(DamageSource.CACTUS, 2F);
        if (name.equals("trapped_deepslate_bricks") && entity instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) entity;
            living.addPotionEffect(new PotionEffect(MobEffects.BLINDNESS, 60, 1));
            Potion darkness = Potion.getPotionFromResourceLocation("farmers_future_delight:darkness");
            if (darkness == null) throw new IllegalStateException("Required FFD darkness effect is missing");
            living.addPotionEffect(new PotionEffect(darkness, 60, 1));
            living.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 60, 1));
            living.addPotionEffect(new PotionEffect(MobEffects.WITHER, 60, 1));
        }
    }
    @SubscribeEvent public static void tick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) return;
        List<Delayed> pending = DELAYED.get(event.world);
        if (pending == null) return;
        List<Runnable> ready = new ArrayList<>();
        for (Iterator<Delayed> iterator = pending.iterator(); iterator.hasNext();) {
            Delayed task = iterator.next();
            if (task.time <= event.world.getTotalWorldTime()) { iterator.remove(); ready.add(task.action); }
        }
        for (Runnable action : ready) action.run();
    }
    @SubscribeEvent public static void unload(WorldEvent.Unload event) { DELAYED.remove(event.getWorld()); }
    private static final class Delayed {
        final long time;
        final Runnable action;
        Delayed(long time, Runnable action) { this.time = time; this.action = action; }
    }
    public abstract static class SpawnerTile extends TileEntityDispenser implements ISidedInventory {
        private static final int[] SLOTS = {0,1,2,3,4,5,6,7,8};
        @Override public String getName() {
            if (hasCustomName()) return super.getName();
            return "tile.sculks_of_arda." + (this instanceof MobSpawnerTile ? "sculk_mob_spawner" : this instanceof GolemSpawnerTile
                    ? "sculk_golem_spawner" : this instanceof RadioactiveSpawnerTile ? "radioactive_warden_spawner" : "shadow_hunter_spawner") + ".name";
        }
        @Override public int[] getSlotsForFace(EnumFacing side) { return SLOTS.clone(); }
        @Override public boolean canInsertItem(int slot, ItemStack stack, EnumFacing side) { return true; }
        @Override public boolean canExtractItem(int slot, ItemStack stack, EnumFacing side) { return true; }
        @Override public boolean hasCapability(Capability<?> capability, EnumFacing side) { return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(capability, side); }
        @Override public <T> T getCapability(Capability<T> capability, EnumFacing side) {
            if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY)
                return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(new SidedInvWrapper(this, side == null ? EnumFacing.UP : side));
            return super.getCapability(capability, side);
        }
    }
    public static final class MobSpawnerTile extends SpawnerTile { }
    public static final class GolemSpawnerTile extends SpawnerTile { }
    public static final class RadioactiveSpawnerTile extends SpawnerTile { }
    public static final class ShadowSpawnerTile extends SpawnerTile { }
}
