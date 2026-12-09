package sculk.of.ixra.world;
import sculk.core.world.SculkPopulation;
import sculk.core.world.SculkHeight;
import sculk.core.world.SculkBiomeProvider;
import sculk.core.world.SculkVerticalBiomes;

import com.google.gson.*;
import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockVine;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import java.util.function.Predicate;
import java.util.function.Function;
import net.minecraft.util.math.MathHelper;
import sculk.of.ixra.content.LegacyBlocks;
import sculk.of.ixra.compat.FfdCompatibility;

/** Interprets the source placed/configured features, including their biome modifiers. */
final class SculkFeatures {
    private static final Map<JsonObject, Predicate<IBlockState>> ORE_TARGETS = new IdentityHashMap<>();
    private static final Map<JsonObject, Function<IBlockState, IBlockState>> ORE_REPLACEMENTS = new IdentityHashMap<>();
    private static final Function<IBlockState, IBlockState> NO_ORE_REPLACEMENT = state -> null;
    private static final Set<String> MODERN_DIRT = new HashSet<>(Arrays.asList(
            "rooted_dirt", "moss_block", "mud", "muddy_mangrove_roots"));
    private static final List<String> STEPS = Arrays.asList("raw_generation", "lakes", "local_modifications", "underground_structures",
            "surface_structures", "strongholds", "underground_ores", "underground_decoration", "fluid_springs", "vegetal_decoration", "top_layer_modification");
    static void populate(World world, Random random, int chunkX, int chunkZ) {
        int startX = chunkX * 16 + 8, startZ = chunkZ * 16 + 8;
        Biome center = world.getBiome(new BlockPos(startX, 100 + SculkHeight.offset(world), startZ));
        SculkBiomeProvider surfaceProvider = SculkVerticalBiomes.owns(world) ? (SculkBiomeProvider) world.getBiomeProvider() : null;
        boolean deepDark = WorldData.supportsDeepDark(world);
        for (int index = 0; index < STEPS.size(); index++) {
            String step = STEPS.get(index);
            if (surfaceProvider != null && "vegetal_decoration".equals(step)) {
                // Core's surface biome sampler uses 4x4 columns. Sample the
                // placement footprint once and share it across all features.
                Map<Biome, Set<String>> byBiome = new IdentityHashMap<>();
                Map<String, Integer> footprints = new LinkedHashMap<>();
                for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) {
                    Biome biome = surfaceProvider.surfaceBiome(startX + x * 4, startZ + z * 4);
                    int cell = 1 << (x + z * 4);
                    Set<String> features = byBiome.get(biome);
                    if (features == null) {
                        features = featuresForStep(biome, index, false);
                        byBiome.put(biome, features);
                    }
                    for (String feature : features) footprints.merge(feature, cell, (a, b) -> a | b);
                }
                for (Map.Entry<String, Integer> feature : footprints.entrySet())
                    placed(world, random, chunkX, chunkZ, feature.getKey(), feature.getValue());
            } else {
                for (String feature : featuresForStep(center, index, deepDark))
                    placed(world, random, chunkX, chunkZ, feature, 0);
            }
        }
    }
    private static Set<String> featuresForStep(Biome biome, int index, boolean deepDark) {
        Set<String> features = new LinkedHashSet<>();
        if (biome instanceof SculkBiome) {
            JsonArray source = ((SculkBiome) biome).definition.getAsJsonArray("features");
            if (index < source.size()) for (JsonElement feature : source.get(index).getAsJsonArray()) {
                String id = feature.getAsString();
                if (id.startsWith("sculks_of_arda:")) features.add(id);
            }
        }
        for (JsonElement element : WorldData.DATA.getAsJsonArray("biome_modifier")) {
            JsonObject modifier = element.getAsJsonObject();
            if (WorldData.text(modifier, "type", "").endsWith("add_features")
                    && STEPS.get(index).equals(WorldData.text(modifier, "step", ""))
                    && (WorldData.matches(modifier.get("biomes"), biome)
                    || deepDark && modifier.get("biomes").toString().contains("deep_dark")))
                features.addAll(WorldData.strings(modifier.get("features")));
        }
        return features;
    }
    private static void placed(World world, Random random, int chunkX, int chunkZ, String id, int surfaceCells) {
        JsonObject definition = WorldData.group("placed_feature").getAsJsonObject(id);
        if (definition == null) throw new IllegalArgumentException("Missing placed feature " + id);
        String configured = definition.get("feature").getAsString();
        OreGenerationSettings oreSettings = OreGenerationSettings.get(id);
        if (!enabledFeature(configured) || oreSettings != null && (!oreSettings.enabled || oreSettings.veinsPerChunk == 0)) return;
        JsonArray placements = definition.getAsJsonArray("placement");
        int attempts = 1;
        JsonObject height = null;
        String heightmap = null;
        int waterDepth = Integer.MAX_VALUE;
        JsonElement filter = null;
        for (JsonElement element : placements) {
            JsonObject placement = element.getAsJsonObject();
            String type = placement.get("type").getAsString();
            if (type.endsWith(":count")) attempts = WorldData.sample(placement.get("count"), random, 1);
            if (type.endsWith(":rarity_filter") && random.nextInt(Math.max(1, WorldData.integer(placement, "chance", 1))) != 0) return;
            if (type.endsWith(":height_range")) height = placement.getAsJsonObject("height");
            if (type.endsWith(":heightmap")) heightmap = WorldData.text(placement, "heightmap", "WORLD_SURFACE_WG");
            if (type.endsWith(":surface_water_depth_filter")) waterDepth = WorldData.integer(placement, "max_water_depth", 0);
            if (type.endsWith(":block_predicate_filter")) filter = placement.get("predicate");
        }
        JsonObject feature = WorldData.group("configured_feature").getAsJsonObject(configured);
        int minOreY = Integer.MIN_VALUE, maxOreY = Integer.MAX_VALUE;
        Function<IBlockState, IBlockState> replacements = null;
        if (oreSettings != null) {
            attempts = oreSettings.veinsPerChunk;
            minOreY = Math.max(WorldData.minY(world) + 1, oreSettings.worldMin(world));
            maxOreY = Math.min(WorldData.maxY(world) - 2, oreSettings.worldMax(world));
            if (minOreY > maxOreY) return;
            replacements = oreReplacements(feature.getAsJsonObject("config"));
            if (replacements == NO_ORE_REPLACEMENT) return;
        }
        for (int attempt = 0; attempt < attempts; attempt++) {
            int dx = random.nextInt(16), dz = random.nextInt(16);
            int x = chunkX * 16 + dx + 8, z = chunkZ * 16 + dz + 8;
            int y = SculkHeight.offset(world);
            if (oreSettings != null) {
                y = minOreY + random.nextInt(maxOreY - minOreY + 1);
            } else if (height != null) {
                int min = WorldData.height(height.getAsJsonObject("min_inclusive"), world);
                int max = WorldData.height(height.getAsJsonObject("max_inclusive"), world);
                y = min + random.nextInt(Math.max(1, max - min + 1));
            }
            if (surfaceCells != 0 && (surfaceCells & 1 << ((dx >> 2) + (dz >> 2) * 4)) == 0) continue;
            if (heightmap != null && height == null) y = SculkPopulation.height(world, x, z, heightmap);
            BlockPos position = new BlockPos(x, y, z);
            if (surfaceCells == 0 && !allowsFeature(world, position, SculkVerticalBiomes.biomeAt(world, position), id)) continue;
            if (waterDepth < Integer.MAX_VALUE) {
                int depth = SculkPopulation.height(world, x, z, "WORLD_SURFACE_WG")
                        - (height == null && heightmap != null && heightmap.startsWith("OCEAN_FLOOR")
                                ? y : SculkPopulation.height(world, x, z, "OCEAN_FLOOR_WG"));
                if (depth > waterDepth) continue;
            }
            if (filter != null && !predicate(world, position, filter.getAsJsonObject())) continue;
            if (oreSettings != null)
                ore(world, random, position, oreSettings.veinSize, replacements, minOreY, maxOreY, oreSettings.veinSize);
            else configured(world, random, position, feature, waterDepth == Integer.MAX_VALUE ? 0 : Math.max(0, waterDepth));
        }
    }
    private static boolean enabledFeature(String id) {
        return !("sculks_of_arda:deep_granulite_amethys_ore".equals(id) && FfdCompatibility.isDisabled("amethystMode"))
                && !("sculks_of_arda:deep_granulite_ancient_debris_ore".equals(id) && FfdCompatibility.isDisabled("netheriteMode"));
    }
    private static boolean allowsFeature(World world, BlockPos position, Biome biome, String id) {
        if (sculk.core.world.SculkVerticalBiomes.owns(world) && !(biome instanceof SculkBiome)) return false;
        if (biome == SculkCaverns.BIOME) {
            JsonObject placed = WorldData.group("placed_feature").getAsJsonObject(id);
            JsonObject configured = placed == null ? null : WorldData.group("configured_feature").getAsJsonObject(placed.get("feature").getAsString());
            return configured != null && WorldData.text(configured,"type","").endsWith(":ore");
        }
        if (biome instanceof SculkBiome) for (JsonElement step : ((SculkBiome) biome).definition.getAsJsonArray("features"))
            for (JsonElement feature : step.getAsJsonArray()) if (id.equals(feature.getAsString())) return true;
        for (JsonElement element : WorldData.DATA.getAsJsonArray("biome_modifier")) {
            JsonObject modifier = element.getAsJsonObject();
            if (WorldData.text(modifier, "type", "").endsWith("add_features") && WorldData.strings(modifier.get("features")).contains(id)
                    && WorldData.matchesAt(modifier.get("biomes"), world, position)) return true;
        }
        return false;
    }
    private static void configured(World world, Random random, BlockPos position, JsonObject definition) {
        configured(world, random, position, definition, 0);
    }
    private static void configured(World world, Random random, BlockPos position, JsonObject definition, int maxTreeWaterDepth) {
        String type = definition.get("type").getAsString();
        JsonObject config = definition.getAsJsonObject("config");
        if (type.endsWith(":ore")) {
            // A modern ore feature samples ONE vein, then tries its ordered
            // target rules at each voxel. Sampling a separate vein per rule
            // multiplied size-64 stone veins fourteenfold and advanced the RNG.
            Function<IBlockState, IBlockState> replacements = oreReplacements(config);
            if (replacements != NO_ORE_REPLACEMENT) ore(world, random, position, WorldData.integer(config, "size", 8), replacements);
        } else if (type.endsWith(":random_patch")) {
            JsonObject placed = config.getAsJsonObject("feature");
            int xz = WorldData.integer(config, "xz_spread", 7), vertical = WorldData.integer(config, "y_spread", 3);
            for (int index = 0; index < WorldData.integer(config, "tries", 128); index++) {
                BlockPos point = position.add(random.nextInt(xz + 1) - random.nextInt(xz + 1),
                        random.nextInt(vertical + 1) - random.nextInt(vertical + 1), random.nextInt(xz + 1) - random.nextInt(xz + 1));
                boolean valid = SculkPopulation.validHeight(world, point.getY());
                for (JsonElement placement : placed.getAsJsonArray("placement")) {
                    JsonObject object = placement.getAsJsonObject();
                    if (object.has("predicate") && !predicate(world, point, object.getAsJsonObject("predicate"))) valid = false;
                }
                if (valid) configured(world, random, point, placed.getAsJsonObject("feature"));
            }
        } else if (type.endsWith(":simple_block")) {
            IBlockState state = WorldData.provider(config.getAsJsonObject("to_place"), random);
            if (state.getBlock() == Blocks.AIR) return;
            if (SculkPopulation.validHeight(world, position.getY()) && state.getBlock().canPlaceBlockAt(world, position)) {
                if (state.getBlock() instanceof BlockDoublePlant) {
                    if (!SculkPopulation.validHeight(world, position.getY() + 1) || !SculkPopulation.air(world, position.up())) return;
                    SculkPopulation.set(world, position, state.withProperty(BlockDoublePlant.HALF, BlockDoublePlant.EnumBlockHalf.LOWER));
                    SculkPopulation.set(world, position.up(), state.withProperty(BlockDoublePlant.HALF, BlockDoublePlant.EnumBlockHalf.UPPER));
                } else SculkPopulation.set(world, position, state);
            }
        } else if (type.endsWith(":tree")) tree(world, random, position, config, maxTreeWaterDepth);
        else if (type.endsWith(":geode")) geode(world, random, position, config);
        else throw new IllegalArgumentException("Unsupported configured feature type: " + type);
    }
    private static Predicate<IBlockState> oreTarget(JsonObject target) {
        Predicate<IBlockState> cached = ORE_TARGETS.get(target);
        if (cached != null) return cached;
        Predicate<IBlockState> result;
        if (target.has("block_state")) {
            IBlockState expected = WorldData.state(target.getAsJsonObject("block_state"));
            result = expected::equals;
        } else {
            String tag = WorldData.text(target, "tag", "");
            Block expected = target.has("block") ? WorldData.state(target.get("block").getAsString()).getBlock()
                    : tag.endsWith("stone_ore_replaceables") ? Blocks.STONE
                    : tag.endsWith("deepslate_ore_replaceables") ? WorldData.state("minecraft:deepslate").getBlock() : null;
            result = state -> state != null && state.getBlock() == expected;
        }
        ORE_TARGETS.put(target, result);
        return result;
    }

    private static Function<IBlockState, IBlockState> oreReplacements(JsonObject config) {
        Function<IBlockState, IBlockState> cached = ORE_REPLACEMENTS.get(config);
        if (cached != null) return cached;
        List<Predicate<IBlockState>> matches = new ArrayList<>();
        List<IBlockState> replacements = new ArrayList<>();
        Map<IBlockState, IBlockState> exactStates = new HashMap<>();
        boolean allExact = true;
        for (JsonElement element : config.getAsJsonArray("targets")) {
            JsonObject target = element.getAsJsonObject(), match = target.getAsJsonObject("target");
            if (!enabledFeature(WorldData.text(target.getAsJsonObject("state"), "Name", ""))) continue;
            if (FfdCompatibility.isDisabled("copperMode") && match.has("block_state")
                    && WorldData.text(match.getAsJsonObject("block_state"), "Name", "").endsWith(":deepslate_copper_ore")) continue;
            IBlockState replacement = WorldData.state(target.getAsJsonObject("state"));
            matches.add(oreTarget(match)); replacements.add(replacement);
            if (match.has("block_state")) exactStates.putIfAbsent(WorldData.state(match.getAsJsonObject("block_state")), replacement);
            else allExact = false;
        }
        // Source size-64 stone features list up to fourteen exact states.
        // A lookup preserves first-match precedence without fourteen failed
        // predicate calls for every air/stone voxel in the sphere union.
        Function<IBlockState, IBlockState> result = matches.isEmpty() ? NO_ORE_REPLACEMENT : allExact ? exactStates::get : state -> {
            for (int index = 0; index < matches.size(); index++)
                if (matches.get(index).test(state)) return replacements.get(index);
            return null;
        };
        ORE_REPLACEMENTS.put(config, result);
        return result;
    }
    /** Classic ellipsoid veins, centred at the placed anchor instead of adding +8 twice. */
    static void ore(World world, Random random, BlockPos center, IBlockState replacement, int size, Predicate<IBlockState> target) {
        ore(world, random, center, size, state -> target.test(state) ? replacement : null);
    }

    private static void ore(World world, Random random, BlockPos center, int size, Function<IBlockState, IBlockState> replacements) {
        ore(world, random, center, size, replacements, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    private static void ore(World world, Random random, BlockPos center, int size, Function<IBlockState, IBlockState> replacements,
                            int minY, int maxY, int blocksRemaining) {
        SculkPopulation.Access access = SculkPopulation.access(world);
        if (size == 1 && blocksRemaining == 1) {
            IBlockState old = access.state(center);
            IBlockState replacement = replacements.apply(old);
            if (replacement != null && replacement != old && ownsPosition(world, center)) access.set(center, replacement);
            return;
        }
        // Ellipsoids overlap heavily. Each coordinate has the same pure target
        // test throughout one vein, and generating geometry consumes no per-
        // voxel randomness, so process each coordinate only on its first visit.
        int horizontal = MathHelper.ceil(size * 3D / 16D + 1.5D);
        int vertical = MathHelper.ceil(size / 16D + 3.5D);
        int width = horizontal * 2 + 1;
        int minimumX = center.getX() - horizontal, minimumY = center.getY() - vertical, minimumZ = center.getZ() - horizontal;
        BitSet visited = new BitSet(width * width * (vertical * 2 + 1));
        // World.setBlockState makes its own immutable copy before callbacks/storage.
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        float angle = random.nextFloat() * (float) Math.PI;
        double dx = MathHelper.sin(angle) * size / 8D, dz = MathHelper.cos(angle) * size / 8D;
        double startY = center.getY() + random.nextInt(3) - 2, endY = center.getY() + random.nextInt(3) - 2;
        if (startY < minY) startY = minY + .5D;
        if (endY < minY) endY = minY + .5D;
        double[] spheres = new double[size * 4];
        double[] ySquares = new double[width], zSquares = new double[width];
        for (int step = 0; step < size; step++) {
            float progress = (float) step / size;
            double variation = random.nextDouble() * size / 16D;
            spheres[step * 4] = center.getX() + dx * (1D - 2D * progress);
            spheres[step * 4 + 1] = startY + (endY - startY) * progress;
            spheres[step * 4 + 2] = center.getZ() + dz * (1D - 2D * progress);
            spheres[step * 4 + 3] = ((MathHelper.sin((float) Math.PI * progress) + 1D) * variation + 1D) / 2D;
        }
        // Modern ore generation also drops spheres entirely inside another.
        // Their voxel union is unchanged, and sampling before culling retains
        // every random call even for spheres that do not need scanning.
        for (int first = 0; first < size - 1; first++) {
            int a = first * 4;
            if (spheres[a + 3] <= 0D) continue;
            for (int second = first + 1; second < size; second++) {
                int b = second * 4;
                if (spheres[b + 3] <= 0D) continue;
                double distanceX = spheres[a] - spheres[b], distanceY = spheres[a + 1] - spheres[b + 1], distanceZ = spheres[a + 2] - spheres[b + 2];
                double difference = spheres[a + 3] - spheres[b + 3];
                if (difference * difference > distanceX * distanceX + distanceY * distanceY + distanceZ * distanceZ) {
                    if (difference > 0D) spheres[b + 3] = -1D;
                    else { spheres[a + 3] = -1D; break; }
                }
            }
        }
        for (int step = 0; step < size; step++) {
            double radius = spheres[step * 4 + 3];
            if (radius <= 0D) continue;
            double x = spheres[step * 4], y = spheres[step * 4 + 1], z = spheres[step * 4 + 2];
            int fromY = MathHelper.floor(y - radius), toY = MathHelper.floor(y + radius);
            int fromZ = MathHelper.floor(z - radius), toZ = MathHelper.floor(z + radius);
            // These divisions depend only on one coordinate, not the other
            // two nested loops. Reuse scratch arrays throughout the vein.
            for (int py = fromY; py <= toY; py++) {
                double ny = (py + .5D - y) / radius;
                ySquares[py - fromY] = ny * ny;
            }
            for (int pz = fromZ; pz <= toZ; pz++) {
                double nz = (pz + .5D - z) / radius;
                zSquares[pz - fromZ] = nz * nz;
            }
            for (int px = MathHelper.floor(x - radius); px <= MathHelper.floor(x + radius); px++) {
                double nx = (px + .5D - x) / radius;
                double nxSquared = nx * nx;
                if (nxSquared >= 1D) continue;
                for (int py = fromY; py <= toY; py++) {
                    double nxySquared = nxSquared + ySquares[py - fromY];
                    if (nxySquared >= 1D || py < minY || py > maxY || !access.validHeight(py)) continue;
                    for (int pz = fromZ; pz <= toZ; pz++) {
                        if (nxySquared + zSquares[pz - fromZ] >= 1D) continue;
                        int index = ((py - minimumY) * width + px - minimumX) * width + pz - minimumZ;
                        if (visited.get(index)) continue;
                        visited.set(index);
                        IBlockState old = access.state(px, py, pz);
                        IBlockState replacement = replacements.apply(old);
                        if (replacement != null && replacement != old) {
                            position.setPos(px, py, pz);
                            if (!ownsPosition(world,position)) continue;
                            access.set(position, replacement);
                            if (--blocksRemaining == 0) return;
                        }
                    }
                }
            }
        }
    }
    private static boolean predicate(World world, BlockPos position, JsonObject predicate) {
        if (predicate.has("offset")) {
            JsonArray offset = predicate.getAsJsonArray("offset");
            position = position.add(offset.get(0).getAsInt(), offset.get(1).getAsInt(), offset.get(2).getAsInt());
        }
        String type = WorldData.text(predicate, "type", "minecraft:true");
        if (type.endsWith(":all_of")) {
            for (JsonElement child : predicate.getAsJsonArray("predicates")) if (!predicate(world, position, child.getAsJsonObject())) return false;
            return true;
        }
        if (type.endsWith(":any_of")) {
            for (JsonElement child : predicate.getAsJsonArray("predicates")) if (predicate(world, position, child.getAsJsonObject())) return true;
            return false;
        }
        if (type.endsWith(":not")) return !predicate(world, position, predicate.getAsJsonObject("predicate"));
        IBlockState current = SculkPopulation.state(world, position);
        if (type.endsWith(":matching_blocks")) {
            for (String block : WorldData.strings(predicate.get("blocks"))) if (current.getBlock() == WorldData.state(block).getBlock()) return true;
            return false;
        }
        if (type.endsWith(":would_survive")) return survives(world, position, WorldData.state(predicate.getAsJsonObject("state")));
        if (type.endsWith(":replaceable")) return current.getMaterial().isReplaceable();
        if (type.endsWith(":solid")) return current.getMaterial().isSolid();
        return SculkPopulation.validHeight(world, position.getY());
    }
    private static boolean survives(World world, BlockPos position, IBlockState plant) {
        if (!SculkPopulation.validHeight(world, position.getY())) return false;
        // Modern WouldSurvivePredicate asks the requested state's survival
        // rule, not whether any solid block is below it. 1.12 leaves and logs
        // are solid too, so that shortcut allowed entire trees on tree crowns.
        if (plant.getBlock() instanceof BlockSapling)
            return saplingSoil(SculkPopulation.state(world, position.down()));
        if (plant.getBlock() instanceof BlockBush)
            return ((BlockBush) plant.getBlock()).canBlockStay(world, position, plant);
        return plant.getBlock().canPlaceBlockAt(world, position);
    }
    private static boolean dirt(IBlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.DIRT || block == Blocks.GRASS || block == Blocks.MYCELIUM) return true;
        for (String path : new String[]{"rooted_dirt", "moss_block"}) {
            String mode = "rooted_dirt".equals(path) ? "rootedDirtMode" : "mossMode";
            if (FfdCompatibility.isDisabled(mode)) continue;
            IBlockState effective = FfdCompatibility.effectiveState("farmers_future_delight:" + path);
            if (effective != null && effective.getBlock() == block) return true;
        }
        ResourceLocation id = block.getRegistryName();
        return id != null && (id.getNamespace().equals("minecraft") || id.getNamespace().equals("farmers_future_delight"))
                && MODERN_DIRT.contains(id.getPath()) && !"rooted_dirt".equals(id.getPath()) && !"moss_block".equals(id.getPath());
    }
    private static boolean saplingSoil(IBlockState state) {
        return dirt(state) || state.getBlock() == Blocks.FARMLAND || LegacyBlocks.isSourcePlantSoil(state.getBlock());
    }
    private static void treeSoil(World world, Random random, BlockPos position, JsonObject config) {
        IBlockState old = SculkPopulation.state(world, position);
        boolean force = config.has("force_dirt") && config.get("force_dirt").getAsBoolean();
        // TrunkPlacer.setDirtAt converts accepted non-dirt soil, grass and
        // mycelium using the configured provider. The provider is an output,
        // not permission to start trees on arbitrary blocks of that material.
        if (force || !dirt(old) || old.getBlock() == Blocks.GRASS || old.getBlock() == Blocks.MYCELIUM)
            SculkPopulation.set(world, position, WorldData.provider(config.getAsJsonObject("dirt_provider"), random));
    }
    private static void tree(World world, Random random, BlockPos position, JsonObject config) {
        tree(world, random, position, config, 0);
    }
    private static void tree(World world, Random random, BlockPos position, JsonObject config, int maxWaterDepth) {
        JsonObject trunk = config.getAsJsonObject("trunk_placer");
        JsonObject foliage = config.getAsJsonObject("foliage_placer");
        int height = WorldData.integer(trunk, "base_height", 5) + random.nextInt(WorldData.integer(trunk, "height_rand_a", 0) + 1)
                + random.nextInt(WorldData.integer(trunk, "height_rand_b", 0) + 1);
        String trunkType = trunk.get("type").getAsString();
        boolean giant = trunkType.contains("giant") || trunkType.contains("mega_jungle");
        int width = giant ? 2 : 1;
        if (!SculkPopulation.validHeight(world, position.getY()) || !SculkPopulation.validHeight(world, position.getY() + height + 3)) return;
        // Validate every root before changing any soil or trunk blocks. This
        // also protects callers of the configured tree without placed filters.
        int[][] rootWaterDepths = new int[width][width];
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) {
            BlockPos root = position.add(x, 0, z);
            if (!saplingSoil(SculkPopulation.state(world, root.down()))) return;
            int depth = treeRootWaterDepth(world, root, maxWaterDepth);
            if (depth < 0) return;
            rootWaterDepths[x][z] = depth;
        }
        for (int y = 0; y <= height; y++) for (int x = 0; x < width; x++) for (int z = 0; z < width; z++)
            if (!canTreeReplace(world, position.add(x, y, z), y < rootWaterDepths[x][z])) return;
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++)
            treeSoil(world, random, position.add(x, -1, z), config);
        IBlockState log = WorldData.provider(config.getAsJsonObject("trunk_provider"), random);
        IBlockState leaves = WorldData.provider(config.getAsJsonObject("foliage_provider"), random);
        List<BlockPos> logs = new ArrayList<>(), leafPositions = new ArrayList<>();
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) {
            BlockPos point = position.add(x, y, z);
            SculkPopulation.set(world, point, log); logs.add(point);
        }
        String foliageType = foliage.get("type").getAsString();
        if (foliageType.contains("mega_pine")) {
            int crown = WorldData.sample(foliage.get("crown_height"), random, 14);
            for (int y = Math.max(0, height - crown); y <= height; y++) {
                int radius = Math.min(4, 1 + (height - y) / 3);
                leafLayer(world, position.up(y), radius, width, leaves, leafPositions);
            }
        } else if (foliageType.contains("acacia")) {
            EnumFacing direction = EnumFacing.HORIZONTALS[random.nextInt(4)];
            for (int branch = 0; branch < 2; branch++) {
                EnumFacing facing = branch == 0 ? direction : direction.getOpposite();
                BlockPos top = position.up(height - (branch == 0 ? 1 : 3));
                for (int length = 1; length <= 3; length++) {
                    top = top.offset(facing).up(length == 2 ? 1 : 0);
                    if (canTreeReplace(world, top)) { SculkPopulation.set(world, top, WorldData.property(log, "axis", facing.getAxis().getName())); logs.add(top); }
                }
                leafLayer(world, top, 3, 1, leaves, leafPositions);
                leafLayer(world, top.up(), 2, 1, leaves, leafPositions);
            }
        } else {
            int foliageHeight = WorldData.integer(foliage, "height", 3);
            int radius = WorldData.sample(foliage.get("radius"), random, 2);
            for (int y = height - foliageHeight; y <= height; y++) leafLayer(world, position.up(y), y == height ? Math.max(1, radius - 1) : radius, width, leaves, leafPositions);
            if (trunkType.contains("mega_jungle")) for (int y = height - 4; y > height / 2; y -= 3 + random.nextInt(3)) {
                EnumFacing direction = EnumFacing.HORIZONTALS[random.nextInt(4)];
                BlockPos end = position.up(y);
                for (int length = 0; length < 4; length++) {
                    end = end.offset(direction).up(length % 2);
                    if (canTreeReplace(world, end)) { SculkPopulation.set(world, end, log); logs.add(end); }
                }
                leafLayer(world, end.up(), 2, 1, leaves, leafPositions);
            }
        }
        // Only the mushroom forest decorators place vines; the other generated decorators place air.
        if (log.getBlock() == WorldData.state("minecraft:mushroom_stem").getBlock()) {
            for (BlockPos point : logs) for (EnumFacing face : EnumFacing.HORIZONTALS) if (random.nextInt(3) > 0 && SculkPopulation.air(world, point.offset(face)))
                SculkPopulation.set(world, point.offset(face), Blocks.VINE.getDefaultState().withProperty(BlockVine.getPropertyFor(face.getOpposite()), true));
            for (BlockPos point : leafPositions) for (EnumFacing face : EnumFacing.HORIZONTALS) if (random.nextFloat() < 0.25F) {
                BlockPos vine = point.offset(face);
                for (int drop = 0; drop < 5 && SculkPopulation.air(world, vine); drop++, vine = vine.down())
                    SculkPopulation.set(world, vine, Blocks.VINE.getDefaultState().withProperty(BlockVine.getPropertyFor(face.getOpposite()), true));
            }
        }
        if (height <= 3 && log.getBlock() == WorldData.state("sculks_of_arda:sculk_log_log").getBlock() && random.nextFloat() < 0.2F)
            for (BlockPos point : logs) for (EnumFacing face : EnumFacing.HORIZONTALS) if (random.nextFloat() <= 0.25F && SculkPopulation.air(world, point.offset(face)))
                SculkPopulation.set(world, point.offset(face), log);
    }
    private static boolean canTreeReplace(World world, BlockPos position) {
        return canTreeReplace(world, position, false);
    }
    private static boolean canTreeReplace(World world, BlockPos position, boolean allowWater) {
        IBlockState state = SculkPopulation.state(world, position);
        // MaterialLiquid is replaceable in 1.12. Water is also deliberately in
        // modern REPLACEABLE_BY_TREES, but AS's eight placed trees all require
        // max_water_depth=0. Only an explicit shallow-water placement may put
        // its root logs in water; ordinary branches/leaves never consume fluid.
        if (SculkPopulation.fluid(world, position) && (!allowWater || !SculkPopulation.water(world, position))) return false;
        return state.getMaterial().isReplaceable() || state.getBlock().isLeaves(state, world, position) || state.getMaterial() == Material.AIR;
    }
    private static int treeRootWaterDepth(World world, BlockPos root, int maximum) {
        int depth = 0;
        BlockPos point = root;
        while (SculkPopulation.fluid(world, point)) {
            if (!SculkPopulation.water(world, point) || ++depth > maximum) return -1;
            point = point.up();
        }
        return depth;
    }
    private static void leafLayer(World world, BlockPos center, int radius, int width, IBlockState leaves, List<BlockPos> positions) {
        if (leaves.getBlock() == Blocks.AIR) return;
        for (int dx = -radius; dx < radius + width; dx++) for (int dz = -radius; dz < radius + width; dz++) {
            if ((dx == -radius || dx == radius + width - 1) && (dz == -radius || dz == radius + width - 1)) continue;
            BlockPos point = center.add(dx, 0, dz);
            if (canTreeReplace(world, point)) { SculkPopulation.set(world, point, leaves); positions.add(point); }
        }
    }
    private static void geode(World world, Random random, BlockPos center, JsonObject config) {
        JsonObject blocks = config.getAsJsonObject("blocks");
        OreGenerationSettings diamond = OreGenerationSettings.get("sculks_of_arda:deep_granulite_diamond_ore");
        int minDiamondY = diamond != null && diamond.customHeight ? diamond.worldMin(world) : Integer.MIN_VALUE;
        int maxDiamondY = diamond != null && diamond.customHeight ? diamond.worldMax(world) : Integer.MAX_VALUE;
        int radius = 4 + random.nextInt(3);
        float alternate = WorldData.number(config, "use_alternate_layer0_chance", 0.083F);
        for (int dx = -radius - 2; dx <= radius + 2; dx++) for (int dy = -radius - 2; dy <= radius + 2; dy++) for (int dz = -radius - 2; dz <= radius + 2; dz++) {
            BlockPos position = center.add(dx, dy, dz);
            if (position.getY() <= WorldData.minY(world) + 5 || !SculkPopulation.validHeight(world, position.getY())) continue;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > radius + 1.5) continue;
            IBlockState old = SculkPopulation.state(world, position);
            if (old.getBlock() == Blocks.BEDROCK || !ownsPosition(world,position)) continue;
            String provider = distance < radius - 1.5 ? "filling_provider" : distance < radius - 0.5 ? (random.nextFloat() < alternate ? "alternate_inner_layer_provider" : "inner_layer_provider")
                    : distance < radius + 0.5 ? "middle_layer_provider" : "outer_layer_provider";
            // This is the source diamond geode, not an amethyst geode. Retain
            // its other layers while omitting the disabled calcite shell.
            if ("middle_layer_provider".equals(provider) && FfdCompatibility.isDisabled("amethystMode")) continue;
            if ("alternate_inner_layer_provider".equals(provider) && diamond != null
                    && (!diamond.enabled || position.getY() < minDiamondY || position.getY() > maxDiamondY))
                provider = "inner_layer_provider";
            SculkPopulation.set(world, position, WorldData.provider(blocks.getAsJsonObject(provider), random));
        }
    }
    private static boolean ownsPosition(World world,BlockPos position) {
        if (!sculk.core.world.SculkVerticalBiomes.owns(world)) return true;
        sculk.core.world.SculkBiomeProvider provider=(sculk.core.world.SculkBiomeProvider)world.getBiomeProvider();
        return provider.biomeAtSource(position.getX(),SculkHeight.toSourceY(position.getY()),position.getZ()) instanceof SculkBiome;
    }
}
