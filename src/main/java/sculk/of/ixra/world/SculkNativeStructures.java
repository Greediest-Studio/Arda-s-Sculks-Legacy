package sculk.of.ixra.world;
import sculk.core.world.SculkChunkGenerator;
import sculk.core.world.SculkHeight;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.*;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.*;
import net.minecraft.world.gen.structure.template.*;

/** Vanilla structure types enabled by the upstream has_structure biome tags. */
final class SculkNativeStructures extends MapGenStructure {
    enum Kind {
        MONUMENT("ocean_monument", "Monument", 32, 5, 10387313),
        PORTAL("ruined_portal_nether", "Ruined_Portal", 40, 15, 34222645),
        FOSSIL("nether_fossil", "Nether_Fossil", 2, 1, 14357921),
        TREASURE("buried_treasure", "Buried_Treasure", 1, 0, 10387320);
        final String tag, name;
        final int spacing, separation, salt;
        Kind(String tag, String name, int spacing, int separation, int salt) {
            this.tag = tag; this.name = name; this.spacing = spacing; this.separation = separation; this.salt = salt;
        }
    }
    private final Kind kind;
    private final SculkChunkGenerator terrain;
    SculkNativeStructures(Kind kind, SculkChunkGenerator terrain) {
        this.kind = kind; this.terrain = terrain;
        range = kind == Kind.MONUMENT ? 5 : kind == Kind.FOSSIL ? 1 : kind == Kind.TREASURE ? 0 : 3;
    }
    static void register() {
        MapGenStructureIO.registerStructure(Start.class, "ArdasNativeStructure");
        MapGenStructureIO.registerStructure(MonumentStart.class, "ArdasOceanMonument");
        MapGenStructureIO.registerStructureComponent(FossilPiece.class, "ArdasNetherFossil");
        MapGenStructureIO.registerStructureComponent(TreasurePiece.class, "ArdasBuriedTreasure");
    }
    @Override public String getStructureName() { return "AS" + kind.name; }
    boolean matchesName(String name) {
        if (kind == Kind.PORTAL && (name.equals("FFDRuinedPortal") || name.equals("ruined_portal")
                || name.equals("minecraft:ruined_portal") || name.equals("farmers_future_delight:ruined_portal"))) return true;
        if (kind == Kind.TREASURE && name.equals("FFDBuriedTreasure")) return true;
        return name.equals(kind.name) || name.equals(kind.tag) || name.equals("minecraft:" + kind.tag)
                || name.equals("farmers_future_delight:" + kind.tag) || name.equals(getStructureName());
    }
    private boolean allowed(int chunkX, int chunkZ) {
        Biome biome = world.getBiome(new BlockPos(chunkX * 16 + 8, 100 + SculkHeight.offset(world), chunkZ * 16 + 8));
        if (!WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/" + kind.tag), biome)) return false;
        if (kind != Kind.MONUMENT) return true;
        List<Biome> allowed = new ArrayList<>();
        for (SculkBiome candidate : LegacyWorld.BIOMES.values())
            if (WorldData.matches(WorldData.group("biome_tags").get("minecraft:has_structure/ocean_monument"), candidate)) allowed.add(candidate);
        return world.getBiomeProvider().areBiomesViable(chunkX * 16 + 8, chunkZ * 16 + 8, 29, allowed);
    }
    @Override protected boolean canSpawnStructureAtCoords(int chunkX, int chunkZ) {
        if (kind == Kind.MONUMENT) return false;
        int regionX = Math.floorDiv(chunkX, kind.spacing), regionZ = Math.floorDiv(chunkZ, kind.spacing);
        Random random = new Random(world.getSeed() + regionX * 341873128712L + regionZ * 132897987541L + kind.salt);
        if (kind == Kind.TREASURE) return random.nextFloat() < 0.01F && allowed(chunkX, chunkZ);
        int spread = kind.spacing - kind.separation;
        int dx = kind == Kind.MONUMENT ? (random.nextInt(spread) + random.nextInt(spread)) / 2 : random.nextInt(spread);
        int dz = kind == Kind.MONUMENT ? (random.nextInt(spread) + random.nextInt(spread)) / 2 : random.nextInt(spread);
        return chunkX == regionX * kind.spacing + dx && chunkZ == regionZ * kind.spacing + dz && allowed(chunkX, chunkZ);
    }
    @Override protected StructureStart getStructureStart(int chunkX, int chunkZ) {
        if (kind == Kind.MONUMENT) {
            return new MonumentStart(world, rand, chunkX, chunkZ);
        }
        Random random = new Random(world.getSeed() ^ chunkX * 341873128712L ^ chunkZ * 132897987541L ^ kind.salt);
        if (kind == Kind.PORTAL) return new Start(chunkX, chunkZ, ruinedPortal((WorldServer) world, chunkX, chunkZ, random, terrain));
        if (kind == Kind.TREASURE) {
            int x = chunkX * 16 + 9, z = chunkZ * 16 + 9;
            return new Start(chunkX, chunkZ, new TreasurePiece(new BlockPos(x, terrain.height(x, z) - 2, z)));
        }
        int x = chunkX * 16 + random.nextInt(16), z = chunkZ * 16 + random.nextInt(16);
        return new Start(chunkX, chunkZ, new FossilPiece(1 + random.nextInt(14), new BlockPos(x, terrain.height(x, z) + 1, z), Rotation.values()[random.nextInt(4)]));
    }
    @Override @Nullable public BlockPos getNearestStructurePos(World world, BlockPos position, boolean unexplored) {
        if (kind == Kind.MONUMENT) return null;
        this.world = world;
        int x = position.getX() >> 4, z = position.getZ() >> 4;
        for (int ring = 0; ring <= 128; ring++) for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
            if (Math.abs(dx) != ring && Math.abs(dz) != ring) continue;
            if (canSpawnStructureAtCoords(x + dx, z + dz) && (!unexplored || !world.isChunkGeneratedAt(x + dx, z + dz)))
                return new BlockPos((x + dx) * 16 + 8, terrain.height((x + dx) * 16 + 8, (z + dz) * 16 + 8), (z + dz) * 16 + 8);
        }
        return null;
    }

    @Override public boolean generateStructure(World world, Random random, net.minecraft.util.math.ChunkPos pos) {
        // Keep the old NBT class registration readable, but never resume an old
        // monument start into newly explored chunks of this dry dimension.
        return kind != Kind.MONUMENT && super.generateStructure(world, random, pos);
    }

    private static StructureComponent ruinedPortal(WorldServer world, int x, int z, Random random, SculkChunkGenerator terrain) {
        try {
            Class<?> generator = Class.forName("xy177.farmersfuturedelight.common.worldgen.MapGenFFDRuinedPortal");
            Method loader = generator.getDeclaredMethod("load", TemplateManager.class, String.class);
            loader.setAccessible(true);
            String name = random.nextFloat() < .05F ? "giant_portal_" + (1 + random.nextInt(3)) : "portal_" + (1 + random.nextInt(10));
            Template template = (Template) loader.invoke(null, world.getSaveHandler().getStructureTemplateManager(), name);
            Rotation rotation = Rotation.values()[random.nextInt(4)];
            Mirror mirror = random.nextBoolean() ? Mirror.NONE : Mirror.FRONT_BACK;
            BlockPos pivot = new BlockPos(template.getSize().getX() / 2, 0, template.getSize().getZ() / 2);
            BlockPos base = new BlockPos(x * 16, 0, z * 16);
            BlockPos origin = base.add(pivot.subtract(Template.transformedBlockPos(new PlacementSettings().setRotation(rotation), pivot)));
            StructureBoundingBox box = templateBounds(origin, template.getSize(), rotation, mirror);
            int offset = SculkHeight.offset(world);
            int height = (random.nextFloat() < .5F ? 27 + random.nextInt(3) : 29 + random.nextInt(72)) + offset;
            while (height > 15 + offset) {
                int supported = 0;
                for (int px : new int[]{box.minX, box.maxX}) for (int pz : new int[]{box.minZ, box.maxZ})
                    if (height <= terrain.height(px, pz)) supported++;
                if (supported >= 3) break;
                height--;
            }
            Class<?> siteType = Class.forName(generator.getName() + "$Site");
            @SuppressWarnings({"unchecked", "rawtypes"}) Object nether = Enum.valueOf((Class<? extends Enum>) siteType, "NETHER");
            Constructor<?> piece = Class.forName(generator.getName() + "$Piece").getDeclaredConstructor(Template.class, String.class,
                    BlockPos.class, Rotation.class, Mirror.class, siteType, boolean.class, long.class);
            piece.setAccessible(true);
            return (StructureComponent) piece.newInstance(template, name, origin.up(height), rotation, mirror, nether, false, random.nextLong());
        } catch (ReflectiveOperationException exception) {
            Throwable reason = exception instanceof InvocationTargetException ? ((InvocationTargetException) exception).getCause() : exception;
            throw new IllegalStateException("FFD ruined portal implementation is unavailable", reason);
        }
    }
    private static StructureBoundingBox templateBounds(BlockPos origin, BlockPos size, Rotation rotation, Mirror mirror) {
        return new StructureBoundingBox(origin, origin.add(Template.transformedBlockPos(new PlacementSettings().setRotation(rotation).setMirror(mirror), size.add(-1, -1, -1))));
    }
    public static final class Start extends StructureStart {
        public Start() { }
        Start(int x, int z, StructureComponent piece) { super(x, z); components.add(piece); updateBoundingBox(); }
        Start(int x, int z, List<StructureComponent> pieces) { super(x, z); components.addAll(pieces); updateBoundingBox(); }
        @Override public boolean isSizeableStructure() { return !components.isEmpty(); }
    }
    /** Vanilla monument rooms are regenerated from the seed after loading, not written into piece NBT. */
    public static final class MonumentStart extends StructureOceanMonument.StartMonument {
        public MonumentStart() { }
        MonumentStart(World world, Random random, int x, int z) {
            super(world, random, x, z);
            for (StructureComponent component : components) shift(component, world.getSeaLevel() - 63);
            updateBoundingBox();
        }
        @Override public void readStructureComponentsFromNBT(World world, NBTTagCompound data) {
            super.readStructureComponentsFromNBT(world, data);
            StructureStart rebuilt = new StructureOceanMonument.StartMonument(world, new Random(world.getSeed()), getChunkPosX(), getChunkPosZ());
            components.clear();
            for (StructureComponent component : rebuilt.getComponents()) { shift(component, world.getSeaLevel() - 63); components.add(component); }
            updateBoundingBox();
        }
        private static void shift(StructureComponent component, int offset) {
            component.offset(0, offset, 0);
            try {
                for (Class<?> type = component.getClass(); type != StructureComponent.class; type = type.getSuperclass())
                    for (Field field : type.getDeclaredFields()) if (List.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        Object value = field.get(component);
                        if (value instanceof List) for (Object child : (List<?>) value)
                            if (child instanceof StructureComponent) shift((StructureComponent) child, offset);
                    }
            } catch (ReflectiveOperationException exception) { throw new IllegalStateException("Cannot adapt nested monument room heights", exception); }
        }
        @Override public void generateStructure(World world, Random random, StructureBoundingBox bounds) {
            for (Iterator<StructureComponent> iterator = components.iterator(); iterator.hasNext();) {
                StructureComponent component = iterator.next();
                if (component.getBoundingBox().intersectsWith(bounds) && !component.addComponentParts(world, random, bounds)) iterator.remove();
            }
        }
    }
    public static final class FossilPiece extends StructureComponent {
        private static final Map<Integer, Template> TEMPLATES = new HashMap<>();
        private int index;
        private BlockPos origin;
        private Rotation rotation;
        public FossilPiece() { }
        FossilPiece(int index, BlockPos origin, Rotation rotation) { super(0); this.index = index; this.origin = origin; this.rotation = rotation; updateBounds(); }
        private static Template template(int index) {
            return TEMPLATES.computeIfAbsent(index, number -> {
                String resource = "/assets/farmers_future_delight/worldgen/26_3/nether/structure/fossil_" + number + ".nbt";
                try (InputStream stream = SculkNativeStructures.class.getResourceAsStream(resource)) {
                    if (stream == null) throw new IllegalStateException("Missing FFD fossil template " + resource);
                    NBTTagCompound data = CompressedStreamTools.readCompressed(stream);
                    NBTTagList palette = data.getTagList("palette", 10);
                    for (int entry = 0; entry < palette.tagCount(); entry++) {
                        NBTTagCompound state = palette.getCompoundTagAt(entry);
                        if (state.hasKey("id", 8)) state.setString("Name", state.getString("id"));
                        if (state.hasKey("properties", 10)) state.setTag("Properties", state.getCompoundTag("properties"));
                    }
                    Template result = new Template(); result.read(data); return result;
                } catch (IOException exception) { throw new IllegalStateException("Cannot read FFD fossil " + resource, exception); }
            });
        }
        private void updateBounds() { boundingBox = templateBounds(origin, template(index).getSize(), rotation, Mirror.NONE); }
        @Override protected void writeStructureToNBT(NBTTagCompound data) { data.setInteger("Template", index); data.setLong("Origin", origin.toLong()); data.setString("Rotation", rotation.name()); }
        @Override protected void readStructureFromNBT(NBTTagCompound data, TemplateManager manager) {
            index = data.getInteger("Template"); origin = BlockPos.fromLong(data.getLong("Origin")); rotation = Rotation.valueOf(data.getString("Rotation")); updateBounds();
        }
        @Override public boolean addComponentParts(World world, Random random, StructureBoundingBox bounds) {
            template(index).addBlocksToWorld(world, origin, (level, position, block) ->
                    block.blockState.getBlock() == Blocks.BONE_BLOCK ? block : null,
                    new PlacementSettings().setRotation(rotation).setBoundingBox(bounds).setIgnoreEntities(true), 2);
            return true;
        }
    }
    public static final class TreasurePiece extends StructureComponent {
        public TreasurePiece() { }
        TreasurePiece(BlockPos position) { super(0); boundingBox = new StructureBoundingBox(position, position); }
        @Override protected void writeStructureToNBT(NBTTagCompound data) { }
        @Override protected void readStructureFromNBT(NBTTagCompound data, TemplateManager manager) { }
        @Override public boolean addComponentParts(World world, Random random, StructureBoundingBox bounds) {
            BlockPos position = new BlockPos(boundingBox.minX, boundingBox.minY, boundingBox.minZ);
            // Source treasure tags target Soul Sculk Plains, whose natural substrate is sculk/deepslate.
            while (position.getY() > WorldData.minY(world) + 5 && !world.getBlockState(position.down()).isFullCube()) position = position.down();
            if (position.getY() <= WorldData.minY(world) + 5) return false;
            boundingBox = new StructureBoundingBox(position, position);
            return generateChest(world, bounds, random, position, new ResourceLocation("sculks_of_arda:chests/buried_treasure"), null);
        }
    }
}
