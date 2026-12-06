package sculk.of.ixra.world;

import com.google.gson.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.IntBinaryOperator;
import javax.annotation.Nullable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.nbt.*;
import net.minecraft.world.gen.structure.*;

/** FFD plans the original jigsaw templates; vanilla saves and clips pieces per chunk. */
final class SculkStructures extends MapGenStructure {
    private final SculkChunkGenerator terrain;
    SculkStructures(SculkChunkGenerator terrain) { this.terrain = terrain; }
    @Override public String getStructureName() { return "ArdasSculks"; }
    TerrainAdjustment terrainAdjustment(int chunkX, int chunkZ) {
        try {
            Class<?> beard = Class.forName("xy177.farmersfuturedelight.common.worldgen.FFDStructureBeard");
            Class<?> builderType = Class.forName(beard.getName() + "$Builder");
            Class<?> adjustmentType = Class.forName(beard.getName() + "$Adjustment");
            Constructor<?> constructor = builderType.getDeclaredConstructor(int.class, int.class, int.class, int.class);
            constructor.setAccessible(true);
            Object builder = constructor.newInstance(chunkX, chunkZ, WorldData.minY(world), WorldData.maxY(world));
            for (StructureStart start : structureMap.values()) if (start instanceof Start && start.isSizeableStructure()
                    && start.getBoundingBox().intersectsWith(chunkX * 16 - 12, chunkZ * 16 - 12, chunkX * 16 + 27, chunkZ * 16 + 27))
                ((Start) start).addTerrain(builder, builderType, adjustmentType);
            Method build = builderType.getDeclaredMethod("build"); build.setAccessible(true);
            Object value = build.invoke(builder);
            Field values = beard.getDeclaredField("values"), minY = beard.getDeclaredField("minY");
            values.setAccessible(true); minY.setAccessible(true);
            return new TerrainAdjustment((float[]) values.get(value), minY.getInt(value));
        } catch (ReflectiveOperationException exception) { throw new IllegalStateException("FFD structure terrain adjustment API changed", exception); }
    }
    static final class TerrainAdjustment {
        final float[] values;
        final int minY, height;
        TerrainAdjustment(float[] values, int minY) { this.values = values; this.minY = minY; height = values.length / 256; }
        float sample(int x, int y, int z) { return y < minY || y >= minY + height ? 0F : values[(z * 16 + x) * height + y - minY]; }
    }
    private boolean selected(int chunkX, int chunkZ, JsonObject definition, World world) {
        JsonObject placement = definition.getAsJsonObject("placement");
        int spacing = WorldData.integer(placement, "spacing", 32), separation = WorldData.integer(placement, "separation", 8);
        int regionX = Math.floorDiv(chunkX, spacing), regionZ = Math.floorDiv(chunkZ, spacing);
        Random random = new Random(regionX * 341873128712L + regionZ * 132897987541L + world.getSeed() + WorldData.integer(placement, "salt", 0));
        return chunkX == regionX * spacing + random.nextInt(Math.max(1, spacing - separation))
                && chunkZ == regionZ * spacing + random.nextInt(Math.max(1, spacing - separation));
    }
    private String structureAt(int x, int z, String wanted) {
        for (Map.Entry<String, JsonElement> entry : WorldData.group("structure_set").entrySet()) {
            JsonObject definition = entry.getValue().getAsJsonObject();
            String id = definition.getAsJsonArray("structures").get(0).getAsJsonObject().get("structure").getAsString();
            if (wanted != null && !wanted.equals(id) && !wanted.equals(id.substring(id.indexOf(':') + 1))) continue;
            JsonObject structure = WorldData.group("structure").getAsJsonObject(id);
            if (selected(x, z, definition, world) && WorldData.matches(structure.get("biomes"), world.getBiome(new BlockPos(x * 16 + 8, 120 + SculkHeight.offset(world), z * 16 + 8)))) return id;
        }
        return null;
    }
    @Override protected boolean canSpawnStructureAtCoords(int chunkX, int chunkZ) { return structureAt(chunkX, chunkZ, null) != null; }
    @Override protected StructureStart getStructureStart(int chunkX, int chunkZ) {
        List<String> ids = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : WorldData.group("structure_set").entrySet()) {
            String id = entry.getValue().getAsJsonObject().getAsJsonArray("structures").get(0).getAsJsonObject().get("structure").getAsString();
            if (id.equals(structureAt(chunkX, chunkZ, id))) ids.add(id);
        }
        return new Start((WorldServer) world, chunkX, chunkZ, ids, terrain);
    }
    @Override @Nullable public BlockPos getNearestStructurePos(World world, BlockPos position, boolean unexplored) {
        return getNearestStructurePos(world, position, unexplored, null);
    }
    @Nullable BlockPos getNearestStructurePos(World world, BlockPos position, boolean unexplored, String name) {
        this.world = world;
        int x = position.getX() >> 4, z = position.getZ() >> 4;
        boolean all = name == null || name.equals(getStructureName());
        for (int radius = 0; radius <= 128; radius++) for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
            int cx = x + dx, cz = z + dz;
            if (structureAt(cx, cz, all ? null : name) != null && (!unexplored || !world.isChunkGeneratedAt(cx, cz)))
                return new BlockPos(cx * 16 + 8, terrain.height(cx * 16 + 8, cz * 16 + 8), cz * 16 + 8);
        }
        return null;
    }
    public static final class Start extends StructureStart {
        private final Map<Integer, String> adaptations = new HashMap<>();
        public Start() { }
        @Override public boolean isSizeableStructure() { return !components.isEmpty(); }
        Start(WorldServer world, int x, int z, List<String> ids, SculkChunkGenerator terrain) {
            super(x, z);
            for (String id : ids) add(world, x, z, id, terrain);
            updateBoundingBox();
        }
        private void add(WorldServer world, int x, int z, String id, SculkChunkGenerator terrain) {
            JsonObject definition = WorldData.group("structure").getAsJsonObject(id);
            ResourceLocation pool = new ResourceLocation(definition.get("start_pool").getAsString());
            Random random = new Random(world.getSeed() ^ x * 341873128712L ^ z * 132897987541L ^ id.hashCode());
            boolean projected = definition.has("project_start_to_heightmap");
            int startHeight = startHeight(definition.getAsJsonObject("start_height"), world, random, projected);
            BlockPos origin = new BlockPos(x * 16, startHeight, z * 16);
            try {
                Class<?> bridge = Class.forName("xy177.farmersfuturedelight.common.worldgen.FFDJigsawPlacement");
                Method plan = null;
                for (Method candidate : bridge.getDeclaredMethods()) if (candidate.getName().equals("plan") && candidate.getParameterTypes().length == 11) plan = candidate;
                if (plan == null) throw new NoSuchMethodException("FFD jigsaw plan with explicit distance/expansion options");
                plan.setAccessible(true);
                Object generated = plan.invoke(null, world, pool, null, WorldData.integer(definition, "size", 1), origin,
                        random, (IntBinaryOperator) (blockX, blockZ) -> terrain.height(blockX, blockZ) + 1 + (projected ? startHeight : 0), projected,
                        null, WorldData.integer(definition, "max_distance_from_center", 64),
                        definition.has("use_expansion_hack") && definition.get("use_expansion_hack").getAsBoolean());
                @SuppressWarnings("unchecked") List<StructureComponent> pieces = (List<StructureComponent>) generated.getClass().getMethod("components", Random.class).invoke(generated, random);
                String adjustment = WorldData.text(definition, "terrain_adaptation", "none");
                for (int index = 0; index < pieces.size(); index++) adaptations.put(components.size() + index, adjustment);
                components.addAll(pieces);
            } catch (ReflectiveOperationException exception) {
                Throwable reason = exception instanceof InvocationTargetException ? ((InvocationTargetException) exception).getCause() : exception;
                throw new IllegalStateException("Unable to generate Sculk structure " + id + " using FFD 1.6.1+", reason);
            }
        }
        private static int startHeight(JsonObject provider, World world, Random random, boolean relative) {
            if (provider == null) return relative ? 0 : SculkHeight.offset(world);
            if (provider.has("absolute")) return relative ? provider.get("absolute").getAsInt() : WorldData.height(provider, world);
            int min = WorldData.height(provider.getAsJsonObject("min_inclusive"), world);
            int max = WorldData.height(provider.getAsJsonObject("max_inclusive"), world);
            String type = WorldData.text(provider, "type", "minecraft:uniform");
            if (type.endsWith(":very_biased_to_bottom")) {
                int inner = WorldData.integer(provider, "inner", 1);
                if (max - min < inner) return relative ? min - SculkHeight.offset(world) : min;
                int first = min + inner + random.nextInt(max - min - inner + 1);
                int second = min + random.nextInt(first - min);
                int sampled = min + random.nextInt(second - min + inner);
                return relative ? sampled - SculkHeight.offset(world) : sampled;
            }
            int sampled = min + random.nextInt(Math.max(1, max - min + 1));
            return relative ? sampled - SculkHeight.offset(world) : sampled;
        }
        void addTerrain(Object builder, Class<?> builderType, Class<?> adjustmentType) throws ReflectiveOperationException {
            for (int index = 0; index < components.size(); index++) {
                String mode = adaptations.getOrDefault(index, "beard_thin");
                if (mode.equals("none")) continue;
                @SuppressWarnings({"unchecked", "rawtypes"}) Object adjustment = Enum.valueOf((Class<? extends Enum>) adjustmentType,
                        mode.equals("bury") ? "BURY" : mode.equals("beard_box") ? "BOX" : "THIN");
                StructureComponent piece = components.get(index);
                Method addTerrain = piece.getClass().getDeclaredMethod("addTerrain", builderType, adjustmentType);
                addTerrain.setAccessible(true); addTerrain.invoke(piece, builder, adjustment);
            }
        }
        @Override public void writeToNBT(NBTTagCompound data) {
            NBTTagList values = new NBTTagList();
            for (int index = 0; index < components.size(); index++) values.appendTag(new NBTTagString(adaptations.getOrDefault(index, "beard_thin")));
            data.setTag("ArdasTerrainAdaptation", values);
        }
        @Override public void readFromNBT(NBTTagCompound data) {
            adaptations.clear();
            NBTTagList values = data.getTagList("ArdasTerrainAdaptation", 8);
            for (int index = 0; index < values.tagCount(); index++) adaptations.put(index, values.getStringTagAt(index));
        }
    }
}
