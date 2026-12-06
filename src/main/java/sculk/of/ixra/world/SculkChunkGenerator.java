package sculk.of.ixra.world;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.*;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.*;
import xy177.farmersfuturedelight.common.worldgen.WorldGenModernCarvers;
import xy177.farmersfuturedelight.common.worldgen.WorldGenModernOreVeins;
import xy177.farmersfuturedelight.common.worldgen.FFDModernStoneProvider;

/** The original three-dimensional density graph, executed by FFD modern noise. */
final class SculkChunkGenerator implements IChunkGenerator {
    private final World world;
    private final SculkModernNoise noise;
    private final WorldGenModernCarvers carvers;
    private final WorldGenModernOreVeins oreVeins;
    private final SculkStructures structures;
    private final SculkMineshaft mineshafts = new SculkMineshaft();
    private final List<SculkNativeStructures> nativeStructures = new ArrayList<>();
    SculkChunkGenerator(World world) {
        this.world = world;
        noise = new SculkModernNoise(world.getSeed());
        carvers = new WorldGenModernCarvers(world.getSeed());
        oreVeins = new WorldGenModernOreVeins(noise.data(), new FFDModernStoneProvider());
        structures = new SculkStructures(this);
        for (SculkNativeStructures.Kind kind : SculkNativeStructures.Kind.values()) nativeStructures.add(new SculkNativeStructures(kind, this));
    }
    int height(int x, int z) {
        return SculkHeight.toWorldY(noise.heightBelow(x, z, SculkHeight.toSourceY(SculkHeight.maxYExclusive())));
    }
    @Override public Chunk generateChunk(int chunkX, int chunkZ) {
        if (!SculkHeight.legacyMode()
                && (WorldData.minY(world) != SculkModernNoise.MIN_Y || WorldData.maxY(world) != SculkModernNoise.MAX_Y))
            throw new IllegalStateException("The Sculk World requires FFD extended-height compatibility");
        boolean mapFeatures = world.getWorldInfo().isMapFeaturesEnabled();
        if (mapFeatures) structures.generate(world, chunkX, chunkZ, null);
        SculkStructures.TerrainAdjustment adaptation = mapFeatures ? structures.terrainAdjustment(chunkX, chunkZ)
                : new SculkStructures.TerrainAdjustment(new float[0], SculkModernNoise.MIN_Y);
        Chunk chunk = new Chunk(world, chunkX, chunkZ);
        SculkTerrainBuffer terrain = new SculkTerrainBuffer(chunk);
        Biome[] biomes = world.getBiomeProvider().getBiomes(null, chunkX * 16, chunkZ * 16, 16, 16);
        com.google.gson.JsonObject settings = WorldData.DATA.getAsJsonObject("dimension").getAsJsonObject("generator").getAsJsonObject("settings");
        IBlockState substrate = WorldData.state(settings.getAsJsonObject("default_block"));
        IBlockState fluid = WorldData.state(settings.getAsJsonObject("default_fluid"));
        SculkAquifer aquifer = new SculkAquifer(noise, chunkX, chunkZ, WorldData.integer(settings, "sea_level", 0), fluid);
        SculkModernNoise.ChunkNoise densities = noise.chunk(chunkX, chunkZ);
        WorldGenModernOreVeins.Sampler veins = oreVeins.sampler(chunkX << 4, chunkZ << 4);
        int[] surfaces = new int[256];
        Arrays.fill(surfaces, SculkModernNoise.MIN_Y);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int globalX = (chunkX << 4) + x, globalZ = (chunkZ << 4) + z;
            SculkModernNoise.ChunkNoise.Column column = densities.column(x, z);
            for (int y = SculkModernNoise.MIN_Y; y < SculkModernNoise.MAX_Y; y++) {
                IBlockState state = aquifer.substance(globalX, y, globalZ, column.density(y) + adaptation.sample(x, SculkHeight.toWorldY(y), z));
                if (state == null) {
                    state = settings.get("ore_veins_enabled").getAsBoolean() ? veins.stateAt(globalX, y, globalZ) : null;
                    if (state == null) state = substrate;
                } else if (aquifer.shouldSchedule()) state = flowing(state);
                if (state.getMaterial().blocksMovement()) surfaces[x + z * 16] = y;
                terrain.set(x, y, z, state);
            }
        }
        SculkSurfaceRules.apply(terrain, biomes, noise);
        carvers.generate(chunkX, chunkZ, new WorldGenModernCarvers.Access() {
            @Override public IBlockState getState(int x, int y, int z) { return terrain.get(x, y, z); }
            @Override public void setState(int x, int y, int z, IBlockState state) { terrain.set(x, y, z, state); }
            @Override public IBlockState carveState(int x, int y, int z) { return aquifer.substance((chunkX << 4) + x, y, (chunkZ << 4) + z, 0D); }
            @Override public boolean shouldScheduleFluidUpdate() { return aquifer.shouldSchedule(); }
            @Override public void scheduleFluidUpdate(int x, int y, int z) { terrain.set(x, y, z, flowing(terrain.get(x, y, z))); }
            @Override public int surfaceY(int x, int z) { return surfaces[x + z * 16]; }
        });
        terrain.install();
        if (mapFeatures) {
            mineshafts.generate(world, chunkX, chunkZ, null);
            for (SculkNativeStructures nativeStructure : nativeStructures) nativeStructure.generate(world, chunkX, chunkZ, null);
        }
        byte[] array = chunk.getBiomeArray();
        for (int index = 0; index < array.length; index++) array[index] = (byte) Biome.getIdForBiome(biomes[index]);
        chunk.generateSkylightMap();
        return chunk;
    }
    private static IBlockState flowing(IBlockState state) {
        if (state.getBlock() == Blocks.WATER) return Blocks.FLOWING_WATER.getStateFromMeta(state.getBlock().getMetaFromState(state));
        if (state.getBlock() == Blocks.LAVA) return Blocks.FLOWING_LAVA.getStateFromMeta(state.getBlock().getMetaFromState(state));
        return state;
    }
    @Override public void populate(int chunkX, int chunkZ) {
        SculkPopulation.enqueue(world, chunkX, chunkZ, populationSeed(chunkX, chunkZ), true);
    }
    void decorate(int chunkX, int chunkZ, Random random) {
        if (world.getWorldInfo().isMapFeaturesEnabled()) {
            structures.generateStructure(world, random, new ChunkPos(chunkX, chunkZ));
            mineshafts.generateStructure(world, random, new ChunkPos(chunkX, chunkZ));
            for (SculkNativeStructures nativeStructure : nativeStructures) nativeStructure.generateStructure(world, random, new ChunkPos(chunkX, chunkZ));
        }
        vanillaOres(random, chunkX, chunkZ);
        SculkFeatures.populate(world, random, chunkX, chunkZ);
        scheduleFluids(chunkX, chunkZ);
        int biomeY = Math.min(SculkHeight.maxYExclusive() - 1, Math.max(SculkHeight.minY(), SculkHeight.toWorldY(120)));
        WorldEntitySpawner.performWorldGenSpawning(world, world.getBiome(new BlockPos(chunkX * 16 + 16, biomeY, chunkZ * 16 + 16)),
                chunkX * 16 + 8, chunkZ * 16 + 8, 16, 16, random);
    }
    private void scheduleFluids(int chunkX, int chunkZ) {
        Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
        if (chunk == null) throw new IllegalStateException("Sculk fluid initialization lost its source chunk");
        for (ExtendedBlockStorage section : chunk.getBlockStorageArray()) {
            if (section == null || section.isEmpty()) continue;
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) {
                net.minecraft.block.Block block = section.get(x, y, z).getBlock();
                if (block == Blocks.FLOWING_WATER || block == Blocks.FLOWING_LAVA)
                    world.scheduleUpdate(new BlockPos((chunkX << 4) + x, section.getYLocation() + y, (chunkZ << 4) + z), block, block.tickRate(world));
            }
        }
    }
    private long populationSeed(int chunkX, int chunkZ) {
        Random random = new Random(world.getSeed());
        long a = random.nextLong() / 2L * 2L + 1L, b = random.nextLong() / 2L * 2L + 1L;
        return (chunkX * a + chunkZ * b) ^ world.getSeed();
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
    @Override public boolean generateStructures(Chunk chunk, int x, int z) { return false; }
    @Override public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos position) {
        if (type == EnumCreatureType.MONSTER) for (SculkNativeStructures structure : nativeStructures)
            if (structure.matchesName("Monument") && structure.isInsideStructure(position))
                return new net.minecraft.world.gen.structure.StructureOceanMonument().getMonsters();
        return world.getBiome(position).getSpawnableList(type);
    }
    @Override @Nullable public BlockPos getNearestStructurePos(World world, String name, BlockPos position, boolean unexplored) {
        if (name.equals("Mineshaft") || name.equals("minecraft:mineshaft") || name.equals("minecraft:mineshaft_mesa"))
            return mineshafts.getNearestStructurePos(world, position, unexplored);
        for (SculkNativeStructures structure : nativeStructures) if (structure.matchesName(name)) return structure.getNearestStructurePos(world, position, unexplored);
        return structures.getNearestStructurePos(world, position, unexplored, name);
    }
    @Override public void recreateStructures(Chunk chunk, int x, int z) {
        if (!world.getWorldInfo().isMapFeaturesEnabled()) return;
        structures.generate(world, x, z, null); mineshafts.generate(world, x, z, null);
        for (SculkNativeStructures structure : nativeStructures) structure.generate(world, x, z, null);
    }
    @Override public boolean isInsideStructure(World world, String name, BlockPos position) {
        for (SculkNativeStructures structure : nativeStructures) if (structure.matchesName(name)) return structure.isInsideStructure(position);
        if (name.equals("Mineshaft")) return mineshafts.isInsideStructure(position);
        return structures.isInsideStructure(position);
    }
}
