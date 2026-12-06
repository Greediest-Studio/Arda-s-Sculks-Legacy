package sculk.of.ixra.world;
import sculk.core.world.SculkHeight;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.*;

/** The source enables normal and badlands mineshafts in different Sculk biomes. */
final class SculkMineshaft extends MapGenMineshaft {
    @Override protected boolean canSpawnStructureAtCoords(int x, int z) {
        if (world == null) return false;
        if (((sculk.core.world.SculkBiomeProvider)world.getBiomeProvider()).undergroundBiome(x*16+8,0,z*16+8)!=SculkCaverns.BIOME) return false;
        Biome biome = world.getBiome(new BlockPos(x * 16 + 8, 64 + SculkHeight.offset(world), z * 16 + 8));
        return (WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/mineshaft"), biome)
                || WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/mineshaft_mesa"), biome))
                && super.canSpawnStructureAtCoords(x, z);
    }
    @Override protected StructureStart getStructureStart(int x, int z) {
        Biome biome = world.getBiome(new BlockPos(x * 16 + 8, 64 + SculkHeight.offset(world), z * 16 + 8));
        boolean mesa = WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/mineshaft_mesa"), biome);
        StructureStart start = new StructureMineshaftStart(world, rand, x, z, mesa ? Type.MESA : Type.NORMAL);
        // Vanilla placement now uses Core's nonzero sea level in both modes.
        return start;
    }
    @Override public BlockPos getNearestStructurePos(World world, BlockPos position, boolean unexplored) {
        this.world = world;
        return super.getNearestStructurePos(world, position, unexplored);
    }
}
