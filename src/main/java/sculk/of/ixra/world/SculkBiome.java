package sculk.of.ixra.world;

import com.google.gson.*;
import java.util.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

final class SculkBiome extends Biome {
    final JsonObject definition;
    final String ambientParticle;
    final float ambientParticleProbability;
    private final JsonObject effects;
    SculkBiome(String id, JsonObject definition) {
        super(properties(id, definition));
        setRegistryName(id);
        this.definition = definition;
        this.effects = definition.getAsJsonObject("effects");
        JsonObject particle = effects == null ? null : effects.getAsJsonObject("particle");
        JsonObject options = particle == null ? null : particle.getAsJsonObject("options");
        ambientParticle = options == null ? "" : new net.minecraft.util.ResourceLocation(WorldData.text(options, "type", "")).toString();
        ambientParticleProbability = particle == null ? 0F : WorldData.number(particle, "probability", 0F);
        spawnableMonsterList.clear();
        spawnableCreatureList.clear();
        spawnableWaterCreatureList.clear();
        spawnableCaveCreatureList.clear();
        topBlock = Blocks.GRASS.getDefaultState();
        fillerBlock = Blocks.DIRT.getDefaultState();
        decorator.treesPerChunk = -999;
        decorator.flowersPerChunk = 0;
        decorator.grassPerChunk = 0;
    }
    private static BiomeProperties properties(String id, JsonObject definition) {
        BiomeProperties properties = new BiomeProperties(sculk.core.compatmap.BiomeNames.readable(id.substring(id.indexOf(':') + 1)))
                .setTemperature(WorldData.number(definition, "temperature", 0.5F))
                .setRainfall(WorldData.number(definition, "downfall", 0.5F))
                .setBaseHeight(0.125F).setHeightVariation(0.1F);
        if (definition.has("has_precipitation") && !definition.get("has_precipitation").getAsBoolean()) properties.setRainDisabled();
        if (definition.has("effects")) properties.setWaterColor(WorldData.integer(definition.getAsJsonObject("effects"), "water_color", 0x3F76E4));
        return properties;
    }
    void resolve() {
        JsonObject settings = WorldData.DATA.getAsJsonObject("dimension").getAsJsonObject("generator").getAsJsonObject("settings");
        for (JsonElement rule : settings.getAsJsonObject("surface_rule").getAsJsonArray("sequence")) {
            JsonObject condition = rule.getAsJsonObject();
            if (!condition.has("if_true")) continue;
            if (!WorldData.matches(condition.getAsJsonObject("if_true").get("biome_is"), this)) continue;
            List<JsonObject> states = new ArrayList<>();
            collectStates(condition.get("then_run"), states);
            if (!states.isEmpty()) topBlock = WorldData.state(states.get(0));
            if (states.size() > 2) fillerBlock = WorldData.state(states.get(2));
        }
        JsonObject spawners = definition.getAsJsonObject("spawners");
        for (Map.Entry<String, JsonElement> category : spawners.entrySet())
            for (JsonElement spawn : category.getValue().getAsJsonArray()) LegacyWorld.addSpawn(this, spawn.getAsJsonObject());
    }
    private static void collectStates(JsonElement element, List<JsonObject> result) {
        if (element == null) return;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("result_state")) result.add(object.getAsJsonObject("result_state"));
            else for (Map.Entry<String, JsonElement> entry : object.entrySet()) collectStates(entry.getValue(), result);
        } else if (element.isJsonArray()) for (JsonElement child : element.getAsJsonArray()) collectStates(child, result);
    }
    @Override public void decorate(World world, Random random, BlockPos position) { }
    @Override @SideOnly(Side.CLIENT) public int getSkyColorByTemp(float temperature) { return WorldData.integer(effects, "sky_color", 0); }
    @Override @SideOnly(Side.CLIENT) public int getGrassColorAtPos(BlockPos position) { return WorldData.integer(effects, "grass_color", 0x004D59); }
    @Override @SideOnly(Side.CLIENT) public int getFoliageColorAtPos(BlockPos position) { return WorldData.integer(effects, "foliage_color", 0x006F80); }
}
