package sculk.of.ixra.world;

import java.util.*;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Decoration must not ask the chunk provider to generate its own neighbours.
 * Keep whole source-chunk jobs until their support area has actually loaded,
 * including across a save/reload. No feature is clipped at an unloaded border.
 */
@Mod.EventBusSubscriber(modid = "sculks_of_arda")
public final class SculkPopulation extends WorldSavedData {
    private static final long TICK_BUDGET_NANOS = 8_000_000L;
    private final Map<Long, Job> pending = new LinkedHashMap<>();
    private final ArrayDeque<Long> checks = new ArrayDeque<>();
    private final Set<Long> scheduled = new HashSet<>();
    private boolean initialized;
    private static final ThreadLocal<Access> ACTIVE = new ThreadLocal<>();

    public SculkPopulation() { this("sculks_of_arda_population"); }
    public SculkPopulation(String name) { super(name); }

    private static SculkPopulation get(World world) {
        String key = "sculks_of_arda_population_" + world.provider.getDimension();
        SculkPopulation data = (SculkPopulation) world.getPerWorldStorage().getOrLoadData(SculkPopulation.class, key);
        if (data == null) {
            data = new SculkPopulation(key);
            world.getPerWorldStorage().setData(key, data);
        }
        return data;
    }

    static void enqueue(World world, int chunkX, int chunkZ, long seed, boolean dimension) {
        if (!(world instanceof WorldServer)) return;
        SculkPopulation data = get(world);
        long key = ChunkPos.asLong(chunkX, chunkZ);
        if (!data.pending.containsKey(key)) {
            data.pending.put(key, new Job(seed, dimension));
            data.markDirty();
        }
        data.schedule(key);
    }

    private void schedule(long key) {
        if (pending.containsKey(key) && scheduled.add(key)) checks.addLast(key);
    }

    private void nearby(int chunkX, int chunkZ) {
        // A newly loaded support chunk can unlock only these sixteen jobs.
        for (int x = chunkX - 2; x <= chunkX + 1; x++)
            for (int z = chunkZ - 2; z <= chunkZ + 1; z++) schedule(ChunkPos.asLong(x, z));
    }

    @SubscribeEvent
    public static void loaded(ChunkEvent.Load event) {
        if (!event.getWorld().isRemote && event.getWorld() instanceof WorldServer)
            get(event.getWorld()).nearby(event.getChunk().x, event.getChunk().z);
    }

    @SubscribeEvent
    public static void tick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.world.isRemote && event.world instanceof WorldServer)
            get(event.world).drain((WorldServer) event.world);
    }

    private void drain(WorldServer world) {
        if (ACTIVE.get() != null) return;
        if (!initialized) {
            initialized = true;
            // Rebuild the transient wake-up queue after a restart using only
            // live chunks, never a scan of all historically pending borders.
            for (Chunk chunk : world.getChunkProvider().getLoadedChunks()) nearby(chunk.x, chunk.z);
        }
        int completed = 0;
        long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
        for (int examined = 0; examined < 128 && completed < 4 && !checks.isEmpty()
                && (completed == 0 || System.nanoTime() < deadline); examined++) {
            long key = checks.removeFirst();
            scheduled.remove(key);
            Job job = pending.get(key);
            if (job == null) continue;
            int x = (int) key, z = (int) (key >>> 32);
            Access access = ready(world, x, z);
            if (access == null) continue;
            boolean falling = BlockFalling.fallInstantly;
            BlockFalling.fallInstantly = true;
            ACTIVE.set(access);
            try {
                Random random = new Random(job.seed);
                if (job.dimension) {
                    if (!(world.getChunkProvider().chunkGenerator instanceof SculkChunkGenerator))
                        throw new IllegalStateException("Sculk decoration queued for another chunk generator");
                    ((SculkChunkGenerator) world.getChunkProvider().chunkGenerator).decorate(x, z, random);
                } else SculkFeatures.populate(world, random, x, z);
                pending.remove(key);
                markDirty();
                completed++;
            } finally {
                ACTIVE.remove();
                BlockFalling.fallInstantly = falling;
            }
        }
    }

    private static Access ready(WorldServer world, int chunkX, int chunkZ) {
        // The largest source ore size is 64: its centreline plus radius extends
        // <13 blocks from an anchor in [8,23]. Trees/geodes/patches fit as well.
        Chunk[] chunks = new Chunk[16];
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
            chunks[x * 4 + z] = world.getChunkProvider().loadedChunks.get(ChunkPos.asLong(chunkX + x - 1, chunkZ + z - 1));
            if (chunks[x * 4 + z] == null) return null;
        }
        return new Access(world, chunkX - 1, chunkZ - 1, chunks);
    }

    static Access access(World world) {
        Access access = ACTIVE.get();
        return access != null && access.world == world ? access : new Access(world, 0, 0, null);
    }

    static boolean validHeight(World world, int y) {
        Access access = ACTIVE.get();
        return access != null && access.world == world ? access.validHeight(y) : WorldData.validHeight(world, y);
    }

    static IBlockState state(World world, BlockPos position) {
        return access(world).state(position);
    }

    static boolean air(World world, BlockPos position) {
        IBlockState state = state(world, position);
        return state.getBlock().isAir(state, world, position);
    }

    static int height(World world, int x, int z, String heightmap) {
        Access access = access(world);
        Chunk chunk = access.chunk(x, z);
        int minimum = access.minimumY, maximum = access.maximumY;
        // The 1.12 height map finds light-blocking blocks, which is not the
        // modern OCEAN_FLOOR/MOTION_BLOCKING predicate. Several source surface
        // blocks are solid but transparent: using that map buries every tree
        // in its own filler layer. Inspect the loaded column's actual states.
        boolean surface = heightmap.startsWith("WORLD_SURFACE");
        boolean oceanFloor = heightmap.startsWith("OCEAN_FLOOR");
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos(x, 0, z);
        for (int y = Math.min(maximum - 1, chunk.getTopFilledSegment() + 15); y >= minimum; y--) {
            position.setY(y);
            IBlockState state = chunk.getBlockState(position);
            boolean matches = surface ? !state.getBlock().isAir(state, world, position)
                    : state.getMaterial().blocksMovement() || !oceanFloor && state.getMaterial().isLiquid();
            if (matches) return y + 1;
        }
        return minimum;
    }

    static void set(World world, BlockPos position, IBlockState state) {
        access(world).set(position, state);
    }

    /** Valid only during one job: no chunk can unload while its server thread runs. */
    static final class Access {
        final World world;
        final int minimumY, maximumY;
        private final int chunkX, chunkZ;
        private final Chunk[] chunks;
        Access(World world, int chunkX, int chunkZ, Chunk[] chunks) {
            this.world = world; this.chunkX = chunkX; this.chunkZ = chunkZ; this.chunks = chunks;
            minimumY = WorldData.minY(world); maximumY = WorldData.maxY(world);
        }
        boolean validHeight(int y) { return y > minimumY && y < maximumY - 1; }
        private Chunk chunk(int x, int z) {
            int cx = (x >> 4) - chunkX, cz = (z >> 4) - chunkZ;
            if (chunks != null && cx >= 0 && cx < 4 && cz >= 0 && cz < 4) return chunks[cx * 4 + cz];
            Chunk result = world.getChunkProvider().getLoadedChunk(x >> 4, z >> 4);
            if (result == null) throw new IllegalStateException("Sculk decoration escaped loaded support area at " + x + "," + z);
            return result;
        }
        IBlockState state(BlockPos position) {
            return validHeight(position.getY()) ? chunk(position.getX(), position.getZ()).getBlockState(position)
                    : Blocks.AIR.getDefaultState();
        }
        void set(BlockPos position, IBlockState state) {
            if (!validHeight(position.getY())) return;
            chunk(position.getX(), position.getZ());
            // Keep ordinary lighting and tile initialization. Bit 16 suppresses observers.
            world.setBlockState(position, state, 2 | 16);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void neighbors(BlockEvent.NeighborNotifyEvent event) {
        // Templates notify neighbours explicitly regardless of their flags.
        // Preserve onBlockAdded (fluid/sensor initialization) while avoiding
        // neighbour physics during assembly of the structure's chunks.
        // Template/native writes are clipped to [8,23] in X/Z: their remaining
        // observer reads are well inside the already loaded 4x4 support area.
        Access access = ACTIVE.get();
        if (access != null && access.world == event.getWorld()) event.setCanceled(true);
    }

    @Override public void readFromNBT(NBTTagCompound data) {
        pending.clear(); checks.clear(); scheduled.clear(); initialized = false;
        NBTTagList list = data.getTagList("Pending", 10);
        for (int index = 0; index < list.tagCount(); index++) {
            NBTTagCompound entry = list.getCompoundTagAt(index);
            pending.put(entry.getLong("Chunk"), new Job(entry.getLong("Seed"), entry.getBoolean("Dimension")));
        }
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound data) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<Long, Job> value : pending.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setLong("Chunk", value.getKey()); entry.setLong("Seed", value.getValue().seed);
            entry.setBoolean("Dimension", value.getValue().dimension); list.appendTag(entry);
        }
        data.setTag("Pending", list);
        return data;
    }

    private static final class Job {
        final long seed;
        final boolean dimension;
        Job(long seed, boolean dimension) { this.seed = seed; this.dimension = dimension; }
    }
}
