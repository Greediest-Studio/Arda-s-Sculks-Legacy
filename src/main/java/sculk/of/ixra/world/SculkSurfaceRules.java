package sculk.of.ixra.world;
import sculk.core.world.SculkTerrainBuffer;
import sculk.core.world.SculkModernNoise;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;

/** Executes the AS surface graph against modern density terrain before population. */
final class SculkSurfaceRules {
    private static final JsonObject SETTINGS = WorldData.group("dimension").getAsJsonObject("generator").getAsJsonObject("settings");
    private static final int MIN_Y = WorldData.integer(WorldData.group("dimension_type"), "min_y", -64);
    private static final int HEIGHT = WorldData.integer(WorldData.group("dimension_type"), "height", 384);
    private static final IBlockState DEFAULT_BLOCK = WorldData.state(SETTINGS.getAsJsonObject("default_block"));
    private static final Rule ROOT = rule(SETTINGS.getAsJsonObject("surface_rule"));

    private SculkSurfaceRules() { }

    static void apply(Chunk chunk, Biome[] biomes, SculkModernNoise noise) {
        SculkTerrainBuffer terrain = new SculkTerrainBuffer(chunk);
        apply(terrain, biomes, noise);
        terrain.install();
    }

    static void apply(SculkTerrainBuffer access, Biome[] biomes, SculkModernNoise noise) {
        apply(access,biomes,noise,null);
    }
    static void apply(SculkTerrainBuffer access, Biome[] biomes, SculkModernNoise noise, sculk.core.world.SculkChunkGenerator generator) {
        if (biomes.length < 256) throw new IllegalArgumentException("A surface pass needs all 256 column biomes");
        Context context = new Context(noise);
        int startX = access.chunkX << 4, startZ = access.chunkZ << 4;
        int northWest = noise.preliminaryHeight(startX, startZ);
        int northEast = noise.preliminaryHeight(startX + 16, startZ);
        int southWest = noise.preliminaryHeight(startX, startZ + 16);
        int southEast = noise.preliminaryHeight(startX + 16, startZ + 16);
        for (int localX = 0; localX < 16; localX++) for (int localZ = 0; localZ < 16; localZ++) {
            context.x = startX + localX;
            context.z = startZ + localZ;
            context.biome = biomes[localX + localZ * 16];
            if (!(context.biome instanceof SculkBiome)) continue;
            context.surfaceDepth = noise.surfaceDepth(context.x, context.z);
            int undergroundCeiling = sculk.core.world.SculkHeight.SOURCE_CAVE_SURFACE_MAX_Y + 1;
            double fractionX = localX / 16.0F, fractionZ = localZ / 16.0F;
            double north = lerp(fractionX, northWest, northEast);
            double south = lerp(fractionX, southWest, southEast);
            context.minimumSurface = (long) Math.floor(lerp(fractionZ, north, south)) + context.surfaceDepth - 8L;
            if(generator!=null && generator.terrainCeiling(context.x,context.z)<320D)
                context.minimumSurface=Math.min(context.minimumSurface,
                        sculk.core.world.SculkHeight.toSourceY(generator.height(context.x,context.z))+context.surfaceDepth-8L);
            context.stoneDepthAbove = 0;
            context.waterHeight = Integer.MIN_VALUE;
            for (int y = MIN_Y + HEIGHT - 1; y >= MIN_Y; y--) {
                IBlockState old = access.get(localX, y, localZ);
                if (old.getBlock() == Blocks.AIR) {
                    context.stoneDepthAbove = 0;
                    context.waterHeight = Integer.MIN_VALUE;
                } else if (old.getMaterial().isLiquid()) {
                    if (context.waterHeight == Integer.MIN_VALUE) context.waterHeight = y + 1;
                } else {
                    context.stoneDepthAbove++;
                    context.y = y;
                    // SurfaceSystem replaces the configured base state only. Structures,
                    // fluids and other materials do not become grass or filler.
                    if (old != DEFAULT_BLOCK) continue;
                    if (y < undergroundCeiling && y > MIN_Y+5) continue;
                    IBlockState replacement = ROOT.apply(context);
                    if (replacement != null && replacement != old) access.set(localX, y, localZ, replacement);
                }
            }
        }
    }

    private static double lerp(double fraction, double start, double end) { return start + fraction * (end - start); }

    private interface Rule { @Nullable IBlockState apply(Context context); }
    private interface Condition { boolean test(Context context); }

    private static Rule rule(JsonObject object) {
        String type = WorldData.text(object, "type", "");
        switch (type) {
            case "minecraft:block": {
                IBlockState state = WorldData.state(object.getAsJsonObject("result_state"));
                return context -> state;
            }
            case "minecraft:sequence": {
                List<Rule> children = new ArrayList<>();
                for (JsonElement child : object.getAsJsonArray("sequence")) children.add(rule(child.getAsJsonObject()));
                return context -> {
                    for (Rule child : children) {
                        IBlockState result = child.apply(context);
                        if (result != null) return result;
                    }
                    return null;
                };
            }
            case "minecraft:condition": {
                Condition test = condition(object.getAsJsonObject("if_true"));
                Rule child = rule(object.getAsJsonObject("then_run"));
                return context -> test.test(context) ? child.apply(context) : null;
            }
            default: throw new IllegalStateException("Unsupported source surface rule " + type);
        }
    }

    private static Condition condition(JsonObject object) {
        String type = WorldData.text(object, "type", "");
        switch (type) {
            case "minecraft:above_preliminary_surface": return context -> context.y >= context.minimumSurface;
            case "minecraft:biome": {
                Set<Biome> allowed = new HashSet<>();
                for (String id : WorldData.strings(object.get("biome_is"))) {
                    Biome biome = LegacyWorld.BIOMES.get(id);
                    if (biome == null) throw new IllegalStateException("Missing surface-rule biome " + id);
                    allowed.add(biome);
                }
                return context -> allowed.contains(context.biome);
            }
            case "minecraft:stone_depth": {
                // All AS rules select floors and have no secondary-depth term.
                if (!"floor".equals(WorldData.text(object, "surface_type", ""))
                        || WorldData.integer(object, "secondary_depth_range", 0) != 0)
                    throw new IllegalStateException("Unsupported source stone-depth rule " + object);
                int offset = WorldData.integer(object, "offset", 0);
                boolean addSurface = flag(object, "add_surface_depth");
                return context -> context.stoneDepthAbove <= 1 + offset + (addSurface ? context.surfaceDepth : 0);
            }
            case "minecraft:water": {
                int offset = WorldData.integer(object, "offset", 0);
                int multiplier = WorldData.integer(object, "surface_depth_multiplier", 0);
                boolean addStone = flag(object, "add_stone_depth");
                return context -> context.waterHeight == Integer.MIN_VALUE
                        || context.y + (addStone ? context.stoneDepthAbove : 0)
                        >= context.waterHeight + offset + context.surfaceDepth * multiplier;
            }
            case "minecraft:vertical_gradient": {
                int lower = anchor(object.getAsJsonObject("true_at_and_below"));
                int upper = anchor(object.getAsJsonObject("false_at_and_above"));
                String randomName = object.get("random_name").getAsString();
                if (upper <= lower) throw new IllegalStateException("Invalid source surface gradient " + object);
                return context -> context.y <= lower || context.y < upper
                        && context.noise.surfaceRandom(randomName, context.x, context.y, context.z)
                        < 1D - (context.y - lower) / (double) (upper - lower);
            }
            default: throw new IllegalStateException("Unsupported source surface condition " + type);
        }
    }

    private static boolean flag(JsonObject object, String name) { return object.has(name) && object.get(name).getAsBoolean(); }
    private static int anchor(JsonObject object) {
        if (object.has("absolute")) return object.get("absolute").getAsInt();
        if (object.has("above_bottom")) return MIN_Y + object.get("above_bottom").getAsInt();
        if (object.has("below_top")) return MIN_Y + HEIGHT - 1 - object.get("below_top").getAsInt();
        throw new IllegalStateException("Unsupported source surface anchor " + object);
    }

    private static final class Context {
        final SculkModernNoise noise;
        int x, y, z, surfaceDepth, stoneDepthAbove, waterHeight;
        long minimumSurface;
        Biome biome;
        Context(SculkModernNoise noise) { this.noise = noise; }
    }

}
