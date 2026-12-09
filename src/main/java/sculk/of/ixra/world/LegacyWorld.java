package sculk.of.ixra.world;
import sculk.core.world.SculkWorldProvider;
import sculk.core.world.SculkPopulation;

import com.google.gson.*;
import java.io.File;
import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.*;
import net.minecraft.entity.player.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.MapGenStructureIO;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import xy177.farmersfuturedelight.common.FFDConfig;
import xy177.farmersfuturedelight.common.world.deep.WorldProviderDeepCaves;
import xy177.farmersfuturedelight.core.FFDHeightHooks;
import sculk.of.ixra.compat.FfdCompatibility;
import sculk.of.ixra.SculksOfArdaMod;

@Mod.EventBusSubscriber(modid = "sculks_of_arda")
public final class LegacyWorld {
    public static int DIMENSION_ID = 737;
    public static int FFD_DEEP_CAVES_DIMENSION_ID;
    public static int MINIMUM_ENTITY_BLOCK_LIGHT = 8;
    public static float SHADER_ENTITY_EMISSIVE_STRENGTH = .35F;
    private static boolean explicitDeepCavesId;
    static DimensionType TYPE;
    static final Map<String, SculkBiome> BIOMES = new LinkedHashMap<>();
    private LegacyWorld() { }

    public static void preInit(File config) {
        LegacyEnvironment.registerTiles();
        Configuration settings = new Configuration(config);
        settings.load();
        sculk.of.ixra.content.MoltenBuckets.configure(settings);
        // required-after:sculk_core guarantees its preInit has already imported
        // legacy values and saved sculk_core.cfg before we remove these aliases.
        if (settings.hasKey("world", "legacyHeightMode")) settings.getCategory("world").remove("legacyHeightMode");
        if (settings.hasKey("world", "sculkDimensionId")) settings.getCategory("world").remove("sculkDimensionId");
        SHADER_ENTITY_EMISSIVE_STRENGTH = settings.getFloat("shaderEntityEmissiveStrength", "rendering", .35F, 0F, 1F,
                "Base-texture emission for AS creatures when an Iris/Actinium shader pack is active. "
                        + "Uses the eyes shader so a skyless dimension cannot turn their entire bodies black. "
                        + "0 disables the supplementary base pass. Separate entity glow-mask textures are not rendered. "
                        + "1 is the full base texture. Default: 0.35. Client-only; does not emit world light.");
        MINIMUM_ENTITY_BLOCK_LIGHT = settings.getInt("minimumEntityBlockLight", "rendering", 8, 0, 15,
                "Minimum displayed block-light level for AS creatures in the Sculk World (client only). "
                        + "Prevents black silhouettes in shaders when this skyless dimension supplies zero world light. "
                        + "Higher existing block light is retained; sky light, spawning and actual world lighting are unchanged. "
                        + "0 disables the ambient display floor; active player night vision retains its display brightness. "
                        + "15 is full block light. Default: 8.");
        // Core imported the previous values on first launch and is now authoritative.
        DIMENSION_ID = sculk.core.SculkCore.DIMENSION_ID;
        TYPE = sculk.core.SculkCore.TYPE;
        int deepCavesId = settings.getInt("ffdDeepCavesDimensionId", "world", 0, 0, 32767,
                "FFD Deep Caves dimension used for AS deep-dark additions. 0 follows FFD's current deepCavesDimensionId. "
                        + "A nonzero override must already be registered with FFD's Deep Caves provider; AS never registers or renumbers it.");
        explicitDeepCavesId = deepCavesId != 0;
        FFD_DEEP_CAVES_DIMENSION_ID = explicitDeepCavesId ? deepCavesId : FFDConfig.deepCavesDimensionId;
        OreGenerationSettings.load(settings);
        if (settings.hasChanged()) settings.save();
        MapGenStructureIO.registerStructure(SculkStructures.Start.class, "ArdasSculksStart");
        SculkNativeStructures.register();
        sculk.core.api.SculkWorldgenRegistry.register(new ResourceLocation("sculks_of_arda", "world"), SculkWorldContribution::new);
        sculk.core.api.SculkWorldgenRegistry.registerExternal(new ResourceLocation("sculks_of_arda", "features"), SculkFeatures::populate);
    }

    @SubscribeEvent
    public static void registerBiomes(RegistryEvent.Register<Biome> event) {
        event.getRegistry().register(SculkCaverns.create());
        for (Map.Entry<String, JsonElement> entry : WorldData.group("biome").entrySet()) {
            SculkBiome biome = new SculkBiome(entry.getKey(), entry.getValue().getAsJsonObject());
            BIOMES.put(entry.getKey(), biome);
            event.getRegistry().register(biome);
        }
    }

    public static void init() {
        if (explicitDeepCavesId && !hasDeepCavesDimension())
            FfdCompatibility.fail(Collections.singletonList("W03 · AS world.ffdDeepCavesDimensionId=" + FFD_DEEP_CAVES_DIMENSION_ID
                    + " 未指向已注册的 FFD 深洞维度。设为 0 跟随 FFD worldgen.deepCavesDimensionId，或填写有效的 FFD 深洞编号；AS 不会注册或重编号该维度。"
                    + "若 FFD 深洞已关闭，你需要将此配置改为true或auto（config/farmers_future_delight/deep_caves/enabled.cfg：general.enabled=true）。"));
        for (SculkBiome biome : BIOMES.values()) biome.resolve();
        SculkCaverns.register();
        for (JsonElement element : WorldData.group("dimension").getAsJsonObject("generator").getAsJsonObject("biome_source").getAsJsonArray("biomes")) {
            JsonObject entry = element.getAsJsonObject();
            sculk.core.api.SculkWorldgenRegistry.registerBiome(new ResourceLocation("sculks_of_arda", "world"),
                    BIOMES.get(entry.get("biome").getAsString()), entry.getAsJsonObject("parameters"));
        }
        for (Biome biome : ForgeRegistries.BIOMES) {
            for (JsonElement element : WorldData.DATA.getAsJsonArray("biome_modifier")) {
                JsonObject modifier = element.getAsJsonObject();
                if (WorldData.text(modifier, "type", "").endsWith("add_spawns") && WorldData.matches(modifier.get("biomes"), biome))
                    addSpawn(biome, modifier.getAsJsonObject("spawners"));
            }
        }
        GameRegistry.registerWorldGenerator((random, chunkX, chunkZ, world, generator, provider) -> {
            if (world.provider.getDimension() != DIMENSION_ID)
                SculkPopulation.enqueue(world, chunkX, chunkZ, random.nextLong(), false);
        }, 1000);
    }

    public static boolean hasDeepCavesDimension() {
        return DimensionManager.isDimensionRegistered(FFD_DEEP_CAVES_DIMENSION_ID)
                && DimensionManager.createProviderFor(FFD_DEEP_CAVES_DIMENSION_ID) instanceof WorldProviderDeepCaves;
    }

    /** The selected world type is known only when the Overworld is constructed. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void validateDeepDarkWorld(WorldEvent.Load event) {
        World world = event.getWorld();
        if (world.isRemote || world.provider.getDimension() != 0) return;
        if (FFDHeightHooks.isExtended(world) || hasDeepCavesDimension()) return;
        String message = "W02 · 当前主世界未启用 FFD 洞穴与山崖扩展高度，也没有有效的 FFD 深洞维度。"
                + "你需要将此配置改为true或auto（config/farmers_future_delight/deep_caves/enabled.cfg：general.enabled=true），"
                + "并将 FFD worldgen.deepCavesDimensionId 设为空闲编号；或选择 FFD 洞穴与山崖世界类型。"
                + "AS world.ffdDeepCavesDimensionId=0 可跟随 FFD，当前解析编号为 " + FFD_DEEP_CAVES_DIMENSION_ID + "。";
        // World construction runs on the server thread. Keep the rejection out
        // of FML's loading-screen API, which is only safe during mod loading.
        if (SculksOfArdaMod.LOGGER != null) SculksOfArdaMod.LOGGER.error(message);
        throw new IllegalStateException(message);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void deepDarkSpawns(WorldEvent.PotentialSpawns event) {
        if (event.getType() != EnumCreatureType.MONSTER || !WorldData.isDeepDark(event.getWorld(), event.getPos())) return;
        for (JsonElement element : WorldData.DATA.getAsJsonArray("biome_modifier")) {
            JsonObject modifier = element.getAsJsonObject();
            if (!WorldData.text(modifier, "type", "").endsWith("add_spawns")
                    || !WorldData.matchesAt(modifier.get("biomes"), event.getWorld(), event.getPos())) continue;
            JsonObject spawn = modifier.getAsJsonObject("spawners");
            EntityEntry entry = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(spawn.get("type").getAsString()));
            if (entry == null || !EntityLiving.class.isAssignableFrom(entry.getEntityClass())) continue;
            @SuppressWarnings("unchecked") Class<? extends EntityLiving> type = (Class<? extends EntityLiving>) entry.getEntityClass();
            boolean exists = false;
            for (Biome.SpawnListEntry existing : event.getList()) if (existing.entityClass == type) exists = true;
            if (!exists) event.getList().add(new Biome.SpawnListEntry(type, WorldData.integer(spawn, "weight", 10),
                    WorldData.integer(spawn, "minCount", 1), WorldData.integer(spawn, "maxCount", 1)));
        }
    }

    static void addSpawn(Biome biome, JsonObject definition) {
        EntityEntry entry = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(definition.get("type").getAsString()));
        if (entry == null || !EntityLiving.class.isAssignableFrom(entry.getEntityClass())) return;
        @SuppressWarnings("unchecked") Class<? extends EntityLiving> type = (Class<? extends EntityLiving>) entry.getEntityClass();
        EnumCreatureType category = WorldData.text(definition, "type", "").endsWith("sculk_fish") ? EnumCreatureType.WATER_CREATURE : EnumCreatureType.MONSTER;
        List<Biome.SpawnListEntry> list = biome.getSpawnableList(category);
        for (Biome.SpawnListEntry existing : list) if (existing.entityClass == type) return;
        list.add(new Biome.SpawnListEntry(type, WorldData.integer(definition, "weight", 10),
                WorldData.integer(definition, "minCount", 1), WorldData.integer(definition, "maxCount", 1)));
    }

    public static boolean activatePortal(World world, BlockPos position, EntityPlayer player) {
        return sculk.core.world.SculkPortals.activate(world,position);
    }
    public static void collidePortal(World world, BlockPos position, Entity entity) {
        sculk.core.world.SculkPortals.collidePortal(world,position,entity);
    }
    public static void transfer(Entity entity, int target) { sculk.core.world.SculkPortals.transfer(entity,target); }
    public static void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandBase() {
            @Override public String getName() { return "teleportssculks"; }
            @Override public String getUsage(ICommandSender sender) { return "/teleportssculks"; }
            @Override public int getRequiredPermissionLevel() { return 4; }
            @Override public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
                transfer(getCommandSenderAsPlayer(sender), DIMENSION_ID);
            }
        });
    }
}
