package sculk.of.ixra.world;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import sculk.core.api.WorldgenContribution;
import sculk.core.world.*;

/** AS-owned structures, surfaces and decoration, hosted by Core's single generator. */
final class SculkWorldContribution implements WorldgenContribution {
    private final World world;
    private final SculkChunkGenerator terrain;
    private final SculkStructures structures;
    private final LegacyMountainCeiling mountains;
    private final SculkMineshaft mineshafts = new SculkMineshaft();
    private final List<SculkNativeStructures> nativeStructures = new ArrayList<>();
    private SculkStructures.TerrainAdjustment adaptation = new SculkStructures.TerrainAdjustment(new float[0], -64);
    SculkWorldContribution(World world,SculkChunkGenerator terrain) {
        this.world=world;this.terrain=terrain;structures=new SculkStructures(terrain);
        mountains=new LegacyMountainCeiling((SculkBiomeProvider)world.getBiomeProvider());
        // Source vanilla structure tags do not enable vanilla buildings in Core's dimension.
    }
    @Override public void prepare(int x,int z) {
        if (world.getWorldInfo().isMapFeaturesEnabled()) {
            structures.generate(world,x,z,null);adaptation=structures.terrainAdjustment(x,z);
        }
    }
    @Override public double densityAdjustment(int x,int y,int z) { return adaptation.sample(x,y,z); }
    @Override public double terrainCeiling(int x,int z) { return mountains.ceiling(x,z); }
    @Override public void surface(SculkTerrainBuffer terrain,Biome[] biomes,SculkModernNoise noise) { SculkSurfaceRules.apply(terrain,biomes,noise,this.terrain); }
    @Override public void underground(SculkTerrainBuffer buffer,SculkModernNoise noise) {
        SculkCaverns.generate(buffer,(SculkBiomeProvider)world.getBiomeProvider(),noise);
        structures.foundations(buffer);
    }
    @Override public void generated(int x,int z) {
        if (!world.getWorldInfo().isMapFeaturesEnabled()) return;
        if (!sculk.core.world.SculkUndergroundPolicy.suppressNativeStructures(world)) mineshafts.generate(world,x,z,null);
        for (SculkNativeStructures structure:nativeStructures) structure.generate(world,x,z,null);
    }
    @Override public void decorate(int chunkX, int chunkZ, Random random) {
        if (world.getWorldInfo().isMapFeaturesEnabled()) {
            structures.generateStructure(world, random, new ChunkPos(chunkX, chunkZ));
            if (!sculk.core.world.SculkUndergroundPolicy.suppressNativeStructures(world)) mineshafts.generateStructure(world, random, new ChunkPos(chunkX, chunkZ));
            for (SculkNativeStructures nativeStructure : nativeStructures) nativeStructure.generateStructure(world, random, new ChunkPos(chunkX, chunkZ));
        }
        vanillaOres(random, chunkX, chunkZ);
        SculkFeatures.populate(world, random, chunkX, chunkZ);
    }
    private void vanillaOres(Random random, int chunkX, int chunkZ) {
        String[] ores = {"coal", "iron", "gold", "redstone", "diamond", "lapis", "copper"};
        int[] counts = {20, 20, 4, 8, 4, 2, 16}, sizes = {17, 9, 9, 8, 4, 7, 10}, tops = {86, 64, 32, 16, 16, 32, 64};
        BlockPos corner = new BlockPos(chunkX * 16, 0, chunkZ * 16);
        IBlockState substrate = WorldData.state("minecraft:deepslate");
        for (int index = 0; index < ores.length; index++) {
            if ("copper".equals(ores[index]) && sculk.of.ixra.compat.FfdCompatibility.isDisabled("copperMode")) continue;
            IBlockState state = WorldData.state("minecraft:deepslate_" + ores[index] + "_ore");
            for (int attempt = 0; attempt < counts[index]; attempt++)
                SculkFeatures.ore(world, random, corner.add(random.nextInt(16) + 8, SculkHeight.toWorldY(-59 + random.nextInt(tops[index] + 59)), random.nextInt(16) + 8),
                        state, sizes[index], block -> block.getBlock() == substrate.getBlock());
        }
    }
    @Override public List<Biome.SpawnListEntry> creatures(EnumCreatureType type, BlockPos position) {
        if (type == EnumCreatureType.MONSTER && structures.isOutpostAt(world, position))
            return SculkOutpostSpawns.entries(type);
        return null;
    }
    @Override @Nullable public BlockPos nearest(World world, String name, BlockPos position, boolean unexplored) {
        if (name.equals("Mineshaft") || name.equals("minecraft:mineshaft") || name.equals("minecraft:mineshaft_mesa"))
            return sculk.core.world.SculkUndergroundPolicy.suppressNativeStructures(world) ? null : mineshafts.getNearestStructurePos(world, position, unexplored);
        for (SculkNativeStructures structure : nativeStructures) if (structure.matchesName(name)) return structure.getNearestStructurePos(world, position, unexplored);
        return structures.getNearestStructurePos(world, position, unexplored, name);
    }
    @Override public void recreate(Chunk chunk, int x, int z) {
        if (!world.getWorldInfo().isMapFeaturesEnabled()) return;
        structures.generate(world, x, z, null);
        if (!sculk.core.world.SculkUndergroundPolicy.suppressNativeStructures(world)) mineshafts.generate(world, x, z, null);
        for (SculkNativeStructures structure : nativeStructures) structure.generate(world, x, z, null);
    }
    @Override public boolean inside(World world, String name, BlockPos position) {
        if (name == null) return false;
        for (SculkNativeStructures structure : nativeStructures) if (structure.matchesName(name)) return structure.isInsideStructure(position);
        if (name.equals("Mineshaft") || name.equals("minecraft:mineshaft") || name.equals("minecraft:mineshaft_mesa"))
            return !sculk.core.world.SculkUndergroundPolicy.suppressNativeStructures(world) && mineshafts.isInsideStructure(position);
        // A positive reply identifies the requested structure, not merely any
        // AS building here. Other mods use that answer before invoking their
        // own structure-generator API (TA's EldritchSpire teleport hook does).
        return structures.isInsideNamedStructure(world, name, position);
    }
}
