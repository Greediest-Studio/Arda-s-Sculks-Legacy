package sculk.of.ixra.content;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/** Inventory and capability callbacks may add/remove tiles even on the server thread. */
final class LoadedTileEntities {
    private LoadedTileEntities() { }

    static TileEntity[] snapshot(World world) {
        return world.loadedTileEntityList.toArray(new TileEntity[0]);
    }

    static boolean isAttached(World world, TileEntity tile) {
        if (tile == null || tile.isInvalid() || tile.getWorld() != world) return false;
        BlockPos position = tile.getPos();
        Chunk chunk = world.getChunkProvider().getLoadedChunk(position.getX() >> 4, position.getZ() >> 4);
        // Inspect the existing map directly: World.getTileEntity can create a
        // tile or load a chunk while merely checking an obsolete snapshot entry.
        return chunk != null && chunk.getTileEntityMap().get(position) == tile;
    }
}
