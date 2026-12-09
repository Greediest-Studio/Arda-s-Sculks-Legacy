package sculk.of.ixra.world;
import sculk.core.world.SculkHeight;

import com.google.common.base.Optional;
import com.google.gson.*;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHugeMushroom;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import sculk.of.ixra.compat.FfdCompatibility;

/** Source world definitions are kept as data, rather than silently losing biome modifiers. */
final class WorldData {
    static final JsonObject DATA = load();
    private static final Map<String, IBlockState> STATES = new HashMap<>();
    private static final Map<JsonObject, IBlockState> JSON_STATES = new IdentityHashMap<>();
    private static Method ffdParser;
    private static Method verticalBiome;
    private static Method deepCaves;
    private static int deepCavesOffset;
    private static Method minimumY, maximumY;

    private static JsonObject load() {
        String path = "/assets/sculks_of_arda/legacy/world.json";
        try (InputStream input = WorldData.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing " + path + "; run tools/port_world.ps1");
            return new JsonParser().parse(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException exception) { throw new IllegalStateException("Cannot load world definitions", exception); }
    }

    static JsonObject group(String name) { return DATA.getAsJsonObject(name); }
    static String text(JsonObject object, String key, String fallback) {
        return object.has(key) ? object.get(key).getAsString() : fallback;
    }
    static int integer(JsonObject object, String key, int fallback) {
        return object.has(key) ? object.get(key).getAsInt() : fallback;
    }
    static float number(JsonObject object, String key, float fallback) {
        return object.has(key) ? object.get(key).getAsFloat() : fallback;
    }
    static List<String> strings(JsonElement element) {
        List<String> result = new ArrayList<>();
        if (element == null || element.isJsonNull()) return result;
        if (element.isJsonArray()) for (JsonElement child : element.getAsJsonArray()) result.add(child.getAsString());
        else result.add(element.getAsString());
        return result;
    }
    static boolean matches(JsonElement filter, Biome biome) {
        if (filter == null || filter.isJsonNull()) return false;
        if (filter.isJsonObject()) {
            JsonObject object = filter.getAsJsonObject();
            if ("neoforge:any".equals(text(object, "type", ""))) return true;
            throw new IllegalArgumentException("Unsupported biome filter " + filter);
        }
        ResourceLocation id = biome.getRegistryName();
        if (id == null) return false;
        for (String entry : strings(filter)) {
            if (entry.startsWith("#")) {
                JsonElement values = group("biome_tags").get(entry.substring(1));
                if (values != null && matches(values, biome)) return true;
            } else if (entry.equals(id.toString()) || entry.equals(id.getPath())) return true;
        }
        return false;
    }
    static boolean matchesAt(JsonElement filter, World world, BlockPos position) {
        if (matches(filter, sculk.core.world.SculkVerticalBiomes.biomeAt(world,position))) return true;
        if (filter != null && !filter.isJsonObject()) for (String id : strings(filter))
            if ((id.equals("deep_dark") || id.endsWith(":deep_dark")) && isDeepDark(world, position)) return true;
        return false;
    }
    static boolean isDeepDark(World world, BlockPos position) {
        if (!supportsDeepDark(world)) return false;
        try {
            if (verticalBiome == null) verticalBiome = Class.forName("xy177.farmersfuturedelight.api.biome.VerticalBiomeRegistry")
                    .getMethod("isBiome", World.class, BlockPos.class, ResourceLocation.class);
            return (Boolean) verticalBiome.invoke(null, world, position, new ResourceLocation("farmers_future_delight:deep_dark"));
        } catch (ReflectiveOperationException exception) { throw new IllegalStateException("FFD vertical biome API is unavailable", exception); }
    }
    static boolean supportsDeepDark(World world) { return world.provider.getDimension() == 0 || isDeepCaves(world); }
    private static boolean isDeepCaves(World world) {
        try {
            if (deepCaves == null) {
                Class<?> type = Class.forName("xy177.farmersfuturedelight.common.world.deep.DeepCaves");
                deepCaves = type.getMethod("isDeepCaves", World.class);
                deepCavesOffset = type.getField("OFFSET").getInt(null);
            }
            return world.provider.getDimension() == LegacyWorld.FFD_DEEP_CAVES_DIMENSION_ID
                    && (Boolean) deepCaves.invoke(null, world);
        } catch (ReflectiveOperationException exception) { throw new IllegalStateException("FFD Deep Caves API is unavailable", exception); }
    }
    static IBlockState state(JsonObject object) {
        // Exported world definitions are immutable. Do not rebuild their state
        // strings for every voxel of every overlapping ore ellipsoid.
        IBlockState cached = JSON_STATES.get(object);
        if (cached != null) return cached;
        String name = text(object, "Name", "minecraft:air");
        // The source tree placement predicate uses the modern oak name; 1.12
        // stores oak as the default variant of the shared sapling block.
        if (name.equals("minecraft:oak_sapling")) name = "minecraft:sapling";
        StringBuilder key = new StringBuilder(name);
        JsonObject properties = object.getAsJsonObject("Properties");
        if (properties != null && !properties.entrySet().isEmpty()) {
            String face = text(properties, "face", "");
            boolean verticalButton = face.equals("floor") || face.equals("ceiling");
            key.append('[');
            for (Map.Entry<String, JsonElement> entry : properties.entrySet()) {
                if (entry.getKey().equals("face")) continue;
                if (key.charAt(key.length() - 1) != '[') key.append(',');
                key.append(entry.getKey()).append('=').append(verticalButton && entry.getKey().equals("facing")
                        ? face.equals("floor") ? "up" : "down" : entry.getValue().getAsString());
            }
            if (verticalButton && !properties.has("facing")) {
                if (key.charAt(key.length() - 1) != '[') key.append(',');
                key.append("facing=").append(face.equals("floor") ? "up" : "down");
            }
            key.append(']');
        }
        IBlockState result = state(key.toString());
        JSON_STATES.put(object, result);
        return result;
    }
    static IBlockState state(String encoded) {
        IBlockState cached = STATES.get(encoded);
        if (cached != null) return cached;
        IBlockState override = FfdCompatibility.overrideState(encoded);
        if (override != null) {
            STATES.put(encoded, override);
            return override;
        }
        int start = encoded.indexOf('[');
        String name = start < 0 ? encoded : encoded.substring(0, start);
        if (name.equals("minecraft:mushroom_stem")) {
            // Modern mushrooms store six face booleans; the 1.12 native stem
            // is the huge-mushroom STEM variant (metadata 10).
            IBlockState stem = Blocks.BROWN_MUSHROOM_BLOCK.getDefaultState()
                    .withProperty(BlockHugeMushroom.VARIANT, BlockHugeMushroom.EnumType.STEM);
            STATES.put(encoded, stem);
            return stem;
        }
        IBlockState result = null;
        try {
            if (ffdParser == null) ffdParser = Class.forName("xy177.farmersfuturedelight.common.worldgen.FFDJigsawPlacement")
                    .getMethod("parseFinalState", String.class);
            result = (IBlockState) ffdParser.invoke(null, encoded);
            if (result.getBlock() == Blocks.AIR && !name.equals("minecraft:air")
                    && !name.equals("minecraft:cave_air") && !name.equals("minecraft:void_air")) result = null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Mod blocks have a smaller property set in 1.12 (e.g. leaves use decayable).
        }
        if (result == null) {
            ResourceLocation id = new ResourceLocation(name);
            Block block = ForgeRegistries.BLOCKS.containsKey(id) ? ForgeRegistries.BLOCKS.getValue(id) : null;
            if (block == null && "minecraft".equals(id.getNamespace())) {
                ResourceLocation ffd = new ResourceLocation("farmers_future_delight", id.getPath());
                if (ForgeRegistries.BLOCKS.containsKey(ffd)) block = ForgeRegistries.BLOCKS.getValue(ffd);
            }
            if (block == null) {
                if ("minecraft:cave_air".equals(name) || "minecraft:void_air".equals(name)) block = Blocks.AIR;
                else throw new IllegalArgumentException("Unresolved worldgen block: " + encoded);
            }
            result = block.getDefaultState();
            if (start >= 0) {
                for (String property : encoded.substring(start + 1, encoded.length() - 1).split(",")) {
                    String[] pair = property.split("=", 2);
                    if (pair.length != 2) continue;
                    result = property(result, pair[0], pair[1]);
                    if ("persistent".equals(pair[0])) result = property(result, "decayable", Boolean.toString(!Boolean.parseBoolean(pair[1])));
                    if ("distance".equals(pair[0])) result = property(result, "check_decay", "false");
                }
            }
        }
        STATES.put(encoded, result);
        return result;
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    static IBlockState property(IBlockState state, String key, String value) {
        for (IProperty property : state.getPropertyKeys()) if (property.getName().equals(key)) {
            Optional parsed = property.parseValue(value);
            if (parsed.isPresent()) return state.withProperty(property, (Comparable) parsed.get());
        }
        return state;
    }
    static IBlockState provider(JsonObject provider, Random random) {
        if (provider.has("state")) return state(provider.getAsJsonObject("state"));
        if (provider.has("entries")) {
            JsonArray entries = provider.getAsJsonArray("entries");
            int total = 0;
            for (JsonElement entry : entries) total += integer(entry.getAsJsonObject(), "weight", 1);
            int choice = random.nextInt(Math.max(1, total));
            for (JsonElement entry : entries) {
                JsonObject weighted = entry.getAsJsonObject();
                choice -= integer(weighted, "weight", 1);
                if (choice < 0) return state(weighted.getAsJsonObject("data"));
            }
        }
        throw new IllegalArgumentException("Unsupported state provider " + provider);
    }
    static int sample(JsonElement value, Random random, int fallback) {
        if (value == null) return fallback;
        if (value.isJsonPrimitive()) return value.getAsInt();
        JsonObject object = value.getAsJsonObject();
        int min = integer(object, "min_inclusive", fallback);
        int max = integer(object, "max_inclusive", min);
        return min + random.nextInt(Math.max(1, max - min + 1));
    }
    static int height(JsonObject anchor, World world) {
        int translation = SculkHeight.offset(world);
        if (translation != 0) {
            // Resolve against the source's full height first. Anchors in the
            // removed upper region stay outside the physical world instead
            // of accumulating at its ceiling.
            int source = anchor.has("absolute") ? anchor.get("absolute").getAsInt()
                    : anchor.has("above_bottom") ? SculkHeight.SOURCE_MIN_Y + anchor.get("above_bottom").getAsInt()
                    : SculkHeight.SOURCE_MAX_Y_EXCLUSIVE - 1 - integer(anchor, "below_top", 0);
            return Math.max(SculkHeight.SOURCE_MIN_Y + 1,
                    Math.min(SculkHeight.SOURCE_MAX_Y_EXCLUSIVE - 2, source)) + translation;
        }
        int bottom = minY(world), top = maxY(world);
        int requested = anchor.has("absolute") ? absoluteY(anchor.get("absolute").getAsInt(), world)
                : anchor.has("above_bottom") ? bottom + anchor.get("above_bottom").getAsInt() : top - 1 - integer(anchor, "below_top", 0);
        return Math.max(bottom + 1, Math.min(top - 2, requested));
    }
    static int absoluteY(int sourceY, World world) {
        return sourceY + (isDeepCaves(world) ? deepCavesOffset : SculkHeight.offset(world));
    }
    static int minY(World world) {
        try {
            if (minimumY == null) minimumY = Class.forName("xy177.farmersfuturedelight.core.FFDHeightHooks").getMethod("minY", World.class);
            return (Integer) minimumY.invoke(null, world);
        } catch (ReflectiveOperationException exception) { throw new IllegalStateException("FFD height API is unavailable", exception); }
    }
    static int maxY(World world) {
        try {
            if (maximumY == null) maximumY = Class.forName("xy177.farmersfuturedelight.core.FFDHeightHooks").getMethod("maxYExclusive", World.class);
            return (Integer) maximumY.invoke(null, world);
        } catch (ReflectiveOperationException exception) { throw new IllegalStateException("FFD height API is unavailable", exception); }
    }
    static boolean validHeight(World world, int y) { return y > minY(world) && y < maxY(world) - 1; }
}
