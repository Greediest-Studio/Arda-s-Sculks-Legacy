package sculk.of.ixra.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;

/** Selects the source multi-noise biomes using quantized climate interval distances. */
final class SculkBiomeProvider extends BiomeProvider {
    private static final String[] PARAMETERS = {"temperature", "humidity", "continentalness", "erosion", "depth", "weirdness"};
    private static final String[] NOISE_FIELDS = {"temperature", "vegetation", "continents", "erosion", "depth", "ridges"};
    private final SculkModernNoise noise;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Biome> biomes;
    private final boolean horizontal;
    private final ThreadLocal<Map<Long, Biome>> columns = ThreadLocal.withInitial(() -> new LinkedHashMap<Long, Biome>(256, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Biome> eldest) { return size() > 2048; }
    });

    SculkBiomeProvider(long seed) {
        noise = new SculkModernNoise(seed);
        JsonObject source = WorldData.group("dimension").getAsJsonObject("generator").getAsJsonObject("biome_source");
        if (!"minecraft:multi_noise".equals(WorldData.text(source, "type", "")))
            throw new IllegalStateException("Unsupported AS biome source " + source);
        List<Biome> unique = new ArrayList<>();
        // Keep the source parameter-list order when two hypercubes have equal fitness.
        for (JsonElement element : source.getAsJsonArray("biomes")) {
            JsonObject definition = element.getAsJsonObject();
            Biome biome = LegacyWorld.BIOMES.get(definition.get("biome").getAsString());
            if (biome == null) throw new IllegalStateException("Missing source biome " + definition.get("biome"));
            entries.add(new Entry(biome, definition.getAsJsonObject("parameters")));
            if (!unique.contains(biome)) unique.add(biome);
        }
        if (entries.isEmpty()) throw new IllegalStateException("AS multi-noise biome list is empty");
        biomes = Collections.unmodifiableList(unique);
        Entry first = entries.get(0);
        boolean sameDepth = true;
        for (Entry entry : entries) sameDepth &= entry.minimum[4] == first.minimum[4] && entry.maximum[4] == first.maximum[4];
        horizontal = sameDepth;
    }

    private Biome sample(int x, int y, int z) {
        // Modern climate sampling runs at quart coordinates; shifts also floor negatives.
        int blockX = x >> 2 << 2, blockY = y >> 2 << 2, blockZ = z >> 2 << 2;
        if (horizontal) {
            // The source's common depth interval adds the same fitness term to
            // every biome. Cache each quart column, including repeated map queries.
            long key = (blockX & 0xFFFFFFFFL) | (long) blockZ << 32;
            Map<Long, Biome> cache = columns.get();
            Biome cached = cache.get(key);
            if (cached != null) return cached;
            Biome biome = climateBiome(blockX, 0, blockZ);
            cache.put(key, biome);
            return biome;
        }
        return climateBiome(blockX, blockY, blockZ);
    }

    private Biome climateBiome(int blockX, int blockY, int blockZ) {
        long[] target = new long[PARAMETERS.length];
        for (int axis = 0; axis < target.length; axis++)
            target[axis] = quantize((float) noise.climate(NOISE_FIELDS[axis], blockX, blockY, blockZ));
        Entry selected = entries.get(0);
        long best = Long.MAX_VALUE;
        for (Entry entry : entries) {
            long distance = entry.fitness(target);
            if (distance < best) { best = distance; selected = entry; }
        }
        return selected.biome;
    }

    private static long quantize(float value) { return (long) (value * 10000.0F); }

    private static final class Entry {
        final Biome biome;
        final long[] minimum = new long[PARAMETERS.length], maximum = new long[PARAMETERS.length];
        final long offset;
        Entry(Biome biome, JsonObject parameters) {
            this.biome = biome;
            for (int axis = 0; axis < PARAMETERS.length; axis++) {
                JsonElement parameter = parameters.get(PARAMETERS[axis]);
                if (parameter.isJsonArray()) {
                    JsonArray interval = parameter.getAsJsonArray();
                    minimum[axis] = quantize(interval.get(0).getAsFloat());
                    maximum[axis] = quantize(interval.get(1).getAsFloat());
                } else minimum[axis] = maximum[axis] = quantize(parameter.getAsFloat());
                if (minimum[axis] > maximum[axis]) throw new IllegalStateException("Reversed climate interval " + parameter);
            }
            offset = quantize(WorldData.number(parameters, "offset", 0));
        }
        long fitness(long[] target) {
            long result = offset * offset;
            for (int axis = 0; axis < target.length; axis++) {
                long distance = Math.max(minimum[axis] - target[axis], target[axis] - maximum[axis]);
                if (distance > 0) result += distance * distance;
            }
            return result;
        }
    }

    @Override public Biome getBiome(BlockPos position) { return sample(position.getX(), position.getY(), position.getZ()); }
    @Override public Biome getBiome(BlockPos position, Biome fallback) { return getBiome(position); }
    @Override public List<Biome> getBiomesToSpawnIn() { return biomes; }
    @Override public Biome[] getBiomesForGeneration(Biome[] reuse, int x, int z, int width, int height) {
        if (reuse == null || reuse.length < width * height) reuse = new Biome[width * height];
        for (int dz = 0; dz < height; dz++) for (int dx = 0; dx < width; dx++)
            reuse[dx + dz * width] = sample((x + dx) * 4, 0, (z + dz) * 4);
        return reuse;
    }
    @Override public Biome[] getBiomes(Biome[] reuse, int x, int z, int width, int height) {
        return getBiomes(reuse, x, z, width, height, false);
    }
    @Override public Biome[] getBiomes(Biome[] reuse, int x, int z, int width, int height, boolean cached) {
        if (reuse == null || reuse.length < width * height) reuse = new Biome[width * height];
        // All source depth intervals are zero: depth contributes the same distance
        // to every candidate, so a legacy 2D biome array remains unambiguous.
        for (int dz = 0; dz < height; dz++) for (int dx = 0; dx < width; dx++)
            reuse[dx + dz * width] = sample(x + dx, 0, z + dz);
        return reuse;
    }
    @Override public boolean areBiomesViable(int x, int z, int radius, List<Biome> allowed) {
        for (int dz = z - radius; dz <= z + radius; dz += 4)
            for (int dx = x - radius; dx <= x + radius; dx += 4)
                if (!allowed.contains(sample(dx, 0, dz))) return false;
        return true;
    }
    @Override public BlockPos findBiomePosition(int x, int z, int radius, List<Biome> allowed, Random random) {
        BlockPos selected = null;
        int count = 0;
        for (int dz = z - radius; dz <= z + radius; dz += 4)
            for (int dx = x - radius; dx <= x + radius; dx += 4)
                if (allowed.contains(sample(dx, 0, dz)) && random.nextInt(++count) == 0)
                    selected = new BlockPos(dx, 0, dz);
        return selected;
    }
}
