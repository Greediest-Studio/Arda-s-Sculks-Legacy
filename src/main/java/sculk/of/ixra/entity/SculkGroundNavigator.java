package sculk.of.ixra.entity;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.Path;
import net.minecraft.pathfinding.PathFinder;
import net.minecraft.pathfinding.PathNavigateGround;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import xy177.farmersfuturedelight.core.FFDHeightHooks;

/** Keeps the source bosses' long detection range without generating terrain to build a path cache. */
final class SculkGroundNavigator extends PathNavigateGround {
    private PathFinder sculkPathFinder;
    private BlockPos destination;
    private long lastRepath;

    SculkGroundNavigator(EntityLiving entity, World world) {
        super(entity, world);
    }

    @Override protected PathFinder getPathFinder() {
        sculkPathFinder = super.getPathFinder();
        return sculkPathFinder;
    }

    @Override @Nullable public Path getPathToPos(BlockPos pos) {
        if (!canNavigate() || !(world instanceof WorldServer)) return null;
        if (currentPath != null && !currentPath.isFinished() && pos.equals(destination)) return currentPath;
        LoadedAccess access = new LoadedAccess((WorldServer) world);
        // Match ground navigation's surface adjustment, including FFD's negative build height.
        int minY = FFDHeightHooks.minY(world), maxY = FFDHeightHooks.maxYExclusive(world);
        BlockPos adjusted = pos;
        if (access.getBlockState(adjusted).getMaterial() == Material.AIR) {
            BlockPos below = adjusted.down();
            while (below.getY() > minY && access.getBlockState(below).getMaterial() == Material.AIR) below = below.down();
            if (below.getY() > minY) adjusted = below.up();
            else {
                while (below.getY() < maxY && access.getBlockState(below).getMaterial() == Material.AIR) below = below.up();
                adjusted = below;
            }
        }
        while (adjusted.getY() < maxY && access.getBlockState(adjusted).getMaterial().isSolid()) adjusted = adjusted.up();
        destination = pos.toImmutable();
        world.profiler.startSection("pathfind");
        try {
            return sculkPathFinder.findPath(access, entity, adjusted, getPathSearchRange());
        } finally {
            world.profiler.endSection();
        }
    }

    @Override @Nullable public Path getPathToEntityLiving(Entity target) {
        return getPathToPos(new BlockPos(target));
    }

    @Override public void updatePath() {
        if (world.getTotalWorldTime() - lastRepath > 20L) {
            if (destination != null) {
                currentPath = null;
                currentPath = getPathToPos(destination);
                lastRepath = world.getTotalWorldTime();
                tryUpdatePath = false;
            }
        } else tryUpdatePath = true;
    }

    /** Missing chunks are solid boundaries. Snapshot only the chunks a path search actually reads. */
    private static final class LoadedAccess implements IBlockAccess {
        private final WorldServer world;
        private final Map<Long, Chunk> chunks = new HashMap<>();
        LoadedAccess(WorldServer world) { this.world = world; }
        @Nullable private Chunk chunk(BlockPos pos) {
            int x = pos.getX() >> 4, z = pos.getZ() >> 4;
            long key = (x & 0xffffffffL) | ((z & 0xffffffffL) << 32);
            if (!chunks.containsKey(key)) chunks.put(key, world.getChunkProvider().getLoadedChunk(x, z));
            return chunks.get(key);
        }
        @Override public IBlockState getBlockState(BlockPos pos) {
            Chunk chunk = chunk(pos);
            return chunk == null ? Blocks.BEDROCK.getDefaultState()
                    : FFDHeightHooks.getBlockState(chunk, pos.getX(), pos.getY(), pos.getZ());
        }
        @Override @Nullable public TileEntity getTileEntity(BlockPos pos) {
            Chunk chunk = chunk(pos);
            return chunk == null ? null : chunk.getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK);
        }
        @Override public boolean isAirBlock(BlockPos pos) {
            IBlockState state = getBlockState(pos);
            return state.getBlock().isAir(state, this, pos);
        }
        @Override public int getStrongPower(BlockPos pos, EnumFacing side) { return getBlockState(pos).getStrongPower(this, pos, side); }
        @Override public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean fallback) {
            return chunk(pos) == null ? fallback : getBlockState(pos).isSideSolid(this, pos, side);
        }
        @Override public int getCombinedLight(BlockPos pos, int light) { return 15 << 20 | light << 4; }
        @Override public Biome getBiome(BlockPos pos) { return net.minecraft.init.Biomes.PLAINS; }
        @Override public WorldType getWorldType() { return world.getWorldType(); }
    }
}
