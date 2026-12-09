package sculk.of.ixra.world;
import sculk.core.world.SculkChunkGenerator;
import sculk.core.world.SculkHeight;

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
    boolean isInsideNamedStructure(World world, String name, BlockPos position) {
        if (getStructureName().equals(name)) {
            this.world = world;
            return isInsideStructure(position);
        }
        String id = name != null && name.indexOf(':') < 0 ? "sculks_of_arda:" + name : name;
        // Reject foreign names before touching saved structure data or chunks.
        // In particular an AS outpost/temple is never TA's EldritchSpire.
        if (id == null || !WorldData.group("structure").has(id)) return false;
        this.world = world;
        initializeStructureData(world);
        for (StructureStart structure : structureMap.values())
            if (structure instanceof Start && structure.isSizeableStructure()
                    && structure.getBoundingBox().isVecInside(position) && ((Start) structure).isStructureAt(id, position)) return true;
        return false;
    }
    boolean isOutpostAt(World world, BlockPos position) {
        // Saved starts are sufficient; never ask the provider to generate a
        // missing neighbour just to answer a natural-spawn query.
        this.world = world;
        initializeStructureData(world);
        for (StructureStart structure : structureMap.values())
            if (structure instanceof Start && structure.isSizeableStructure()
                    && structure.getBoundingBox().isVecInside(position) && ((Start) structure).isOutpostAt(position)) return true;
        return false;
    }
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
            String id = structureAt(cx, cz, all ? null : name);
            if (id != null && (!unexplored || !world.isChunkGeneratedAt(cx, cz))
                    && new Start((WorldServer) world, cx, cz, Collections.singletonList(id), terrain).isSizeableStructure())
                return new BlockPos(cx * 16 + 8, terrain.height(cx * 16 + 8, cz * 16 + 8), cz * 16 + 8);
        }
        return null;
    }
    /** The source's surface jigsaws are land buildings, not ocean-floor structures. */
    static boolean requiresDrySurface(JsonObject definition) {
        String heightmap = WorldData.text(definition, "project_start_to_heightmap", "");
        return (heightmap.equals("WORLD_SURFACE_WG") || heightmap.equals("WORLD_SURFACE"))
                && WorldData.text(definition, "step", "surface_structures").equals("surface_structures")
                && !WorldData.text(definition, "terrain_adaptation", "none").equals("bury");
    }
    @FunctionalInterface interface DrySurface { boolean test(int x, int z); }
    static boolean hasDryFootprint(List<? extends StructureComponent> pieces, DrySurface dry) {
        Set<Long> checked = new HashSet<>();
        for (StructureComponent piece : pieces) {
            StructureBoundingBox bounds = piece.getBoundingBox();
            // Sampling only the root's center misses shores and lakes inside
            // a large temple/outpost. Check the complete rotated footprint,
            // including its interior, without ever consulting world chunks.
            for (int x = bounds.minX; x <= bounds.maxX; x++) for (int z = bounds.minZ; z <= bounds.maxZ; z++) {
                long key = ((long) x << 32) ^ (z & 0xffffffffL);
                if (checked.add(key) && !dry.test(x, z)) return false;
            }
        }
        return true;
    }
    static boolean hasGroundedFootprint(List<? extends StructureComponent> pieces,IntBinaryOperator height){
        Map<Long,Integer> bases=new HashMap<>();
        for(StructureComponent piece:pieces){StructureBoundingBox b=piece.getBoundingBox();
            for(int x=b.minX;x<=b.maxX;x++)for(int z=b.minZ;z<=b.maxZ;z++)
                bases.merge(((long)x<<32)^(z&0xffffffffL),b.minY,Math::min);
        }
        for(Map.Entry<Long,Integer> column:bases.entrySet()){
            int x=(int)(column.getKey()>>32),z=(int)(long)column.getKey();
            if(column.getValue()-1-height.applyAsInt(x,z)>8)return false;
        }
        return true;
    }
    void foundations(sculk.core.world.SculkTerrainBuffer terrain){
        Map<Long,Integer> bases=new HashMap<>();
        for(StructureStart start:structureMap.values())if(start instanceof Start&&start.isSizeableStructure())
            for(StructureComponent piece:start.getComponents()){
                StructureBoundingBox b=piece.getBoundingBox();
                for(int x=Math.max(b.minX,terrain.chunkX*16);x<=Math.min(b.maxX,terrain.chunkX*16+15);x++)
                    for(int z=Math.max(b.minZ,terrain.chunkZ*16);z<=Math.min(b.maxZ,terrain.chunkZ*16+15);z++)
                        bases.merge(((long)x<<32)^(z&0xffffffffL),b.minY,Math::min);
            }
        net.minecraft.block.state.IBlockState stone=WorldData.state("minecraft:deepslate");
        for(Map.Entry<Long,Integer> column:bases.entrySet()){
            int x=(int)(column.getKey()>>32)&15,z=(int)(long)column.getKey()&15,y=SculkHeight.toSourceY(column.getValue())-1;
            for(int depth=0;depth<8&&y-depth>-64;depth++){
                if(terrain.get(x,y-depth,z).getMaterial().blocksMovement())break;
                terrain.set(x,y-depth,z,stone);
            }
        }
    }
    public static final class Start extends StructureStart {
        private final Map<Integer, String> adaptations = new HashMap<>();
        private final Map<Integer, String> structureIds = new HashMap<>();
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
                // terrain.height is the solid density surface, which is the
                // ocean floor below sea level. Projecting a land structure to
                // it must not silently turn that building into a sunken one.
                // The generator's probe also accounts for local aquifer water.
                if (requiresDrySurface(definition) && !hasDryFootprint(pieces, terrain::isDrySurface)) return;
                if(requiresDrySurface(definition)&&!hasGroundedFootprint(pieces,terrain::height))return;
                String adjustment = WorldData.text(definition, "terrain_adaptation", "none");
                for (int index = 0; index < pieces.size(); index++) {
                    adaptations.put(components.size() + index, adjustment);
                    structureIds.put(components.size() + index, id);
                }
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
        boolean isOutpostAt(BlockPos position) {
            return isStructureAt("sculks_of_arda:sculk_outpost", position);
        }
        boolean isStructureAt(String id, BlockPos position) {
            for (int index = 0; index < components.size(); index++)
                if (id.equals(structureIds.get(index))
                        && components.get(index).getBoundingBox().isVecInside(position)) return true;
            return false;
        }
        @Override public void writeToNBT(NBTTagCompound data) {
            NBTTagList values = new NBTTagList();
            for (int index = 0; index < components.size(); index++) values.appendTag(new NBTTagString(adaptations.getOrDefault(index, "beard_thin")));
            data.setTag("ArdasTerrainAdaptation", values);
            NBTTagList ids = new NBTTagList();
            for (int index = 0; index < components.size(); index++) ids.appendTag(new NBTTagString(structureIds.getOrDefault(index, "")));
            data.setTag("ArdasStructureIds", ids);
        }
        @Override public void readFromNBT(NBTTagCompound data) {
            adaptations.clear(); structureIds.clear();
            NBTTagList values = data.getTagList("ArdasTerrainAdaptation", 8);
            for (int index = 0; index < values.tagCount(); index++) adaptations.put(index, values.getStringTagAt(index));
            NBTTagList ids = data.getTagList("ArdasStructureIds", 8);
            NBTTagList children = data.getTagList("Children", 10);
            for (int index = 0; index < components.size(); index++) {
                String id = index < ids.tagCount() ? ids.getStringTagAt(index) : "";
                // Older AS starts saved FFD's Element JSON but no structure
                // IDs. Recover outposts from that exact template resource,
                // including layered/sharded pools, without regenerating them.
                if (id.isEmpty() && index < children.tagCount()
                        && SculkOutpostSpawns.isOutpostElement(children.getCompoundTagAt(index).getString("Element")))
                    id = "sculks_of_arda:sculk_outpost";
                if (!id.isEmpty()) structureIds.put(index, id);
            }
        }
    }
}
