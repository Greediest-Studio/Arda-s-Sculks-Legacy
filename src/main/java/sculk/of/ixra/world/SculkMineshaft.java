package sculk.of.ixra.world;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.*;

/** The source enables normal and badlands mineshafts in different Sculk biomes. */
final class SculkMineshaft extends MapGenMineshaft {
    @Override protected boolean canSpawnStructureAtCoords(int x, int z) {
        if (world == null) return false;
        Biome biome = world.getBiome(new BlockPos(x * 16 + 8, 64 + SculkHeight.offset(world), z * 16 + 8));
        return (WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/mineshaft"), biome)
                || WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/mineshaft_mesa"), biome))
                && super.canSpawnStructureAtCoords(x, z);
    }
    @Override protected StructureStart getStructureStart(int x, int z) {
        Biome biome = world.getBiome(new BlockPos(x * 16 + 8, 64 + SculkHeight.offset(world), z * 16 + 8));
        boolean mesa = WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/mineshaft_mesa"), biome);
        StructureStart start = new StructureMineshaftStart(world, rand, x, z, mesa ? Type.MESA : Type.NORMAL);
        int translation = SculkHeight.offset(world);
        if (translation != 0 && !mesa) {
            // At source sea level zero, vanilla markAvailableHeight places the
            // top at piece-height + 1 without a vertical random offset. Restore
            // that position and then translate, without mutating the World's
            // shared sea level during concurrent terrain generation. Mesa
            // mineshafts already derive their full translation from sea level.
            int delta = start.getBoundingBox().getYSize() + 1 + translation - start.getBoundingBox().maxY;
            start.getBoundingBox().offset(0, delta, 0);
            for (StructureComponent piece : start.getComponents()) piece.offset(0, delta, 0);
        }
        return start;
    }
    @Override public BlockPos getNearestStructurePos(World world, BlockPos position, boolean unexplored) {
        this.world = world;
        return super.getNearestStructurePos(world, position, unexplored);
    }
}
