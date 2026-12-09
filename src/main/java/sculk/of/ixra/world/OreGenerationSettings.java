package sculk.of.ixra.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;
import sculk.core.world.SculkHeight;

final class OreGenerationSettings {
    private static final Map<String, OreGenerationSettings> BY_ID = new HashMap<>();
    private static final String[] ORES = {
            "diamond_sculk_ore", "emerald_sculk_ore", "gold_sculk_ore", "quartz_sculk_ore",
            "deep_granulite_amethys_ore", "deep_granulite_ancient_debris_ore", "deep_granulite_diamond_ore",
            "deep_granulite_emerald_ore", "deep_granulite_gold_ore", "deep_granulite_sculkerite_ore",
            "resin_ancient_granite", "sacred_obsidian_ore"
    };

    final boolean enabled;
    final int veinSize, veinsPerChunk, minY, maxY;
    final boolean customHeight;

    private OreGenerationSettings(Configuration settings, String id, int size, int count, int bottom, int top) {
        String category = "ore_generation." + id;
        enabled = settings.getBoolean("enabled", category, true,
                "Allow natural generation of this mineral. Applies to veins and any geode that contains it.");
        veinSize = settings.getInt("veinSize", category, size, 1, 64,
                "Maximum blocks per vein. The actual count depends on the vein shape and replaceable blocks.");
        veinsPerChunk = settings.getInt("veinsPerChunk", category, count, 0, 64,
                "Vein attempts per chunk. Set to 0 to skip veins.");
        minY = settings.getInt("minY", category, bottom, SculkHeight.SOURCE_MIN_Y, SculkHeight.SOURCE_MAX_Y_EXCLUSIVE - 1,
                "Inclusive minimum source Y. Legacy Sculk World adds 64; FFD Deep Caves uses its own offset.");
        maxY = settings.getInt("maxY", category, top, SculkHeight.SOURCE_MIN_Y, SculkHeight.SOURCE_MAX_Y_EXCLUSIVE - 1,
                "Inclusive maximum source Y. A range with maxY below minY generates no veins or geode ore.");
        customHeight = minY != bottom || maxY != top;
    }

    static void load(Configuration settings) {
        settings.setCategoryComment("ore_generation", "Natural generation of the minerals added by Arda's Sculks. Restart to apply changes.");
        BY_ID.clear();
        for (String path : ORES) {
            String id = "sculks_of_arda:" + path;
            JsonObject placed = WorldData.group("placed_feature").getAsJsonObject(id);
            JsonObject config = WorldData.group("configured_feature")
                    .getAsJsonObject(placed.get("feature").getAsString()).getAsJsonObject("config");
            int count = 1, bottom = SculkHeight.SOURCE_MIN_Y, top = SculkHeight.SOURCE_MAX_Y_EXCLUSIVE - 1;
            for (JsonElement element : placed.getAsJsonArray("placement")) {
                JsonObject modifier = element.getAsJsonObject();
                String type = modifier.get("type").getAsString();
                if ("minecraft:count".equals(type)) count = modifier.get("count").getAsInt();
                if ("minecraft:height_range".equals(type)) {
                    JsonObject height = modifier.getAsJsonObject("height");
                    bottom = height.getAsJsonObject("min_inclusive").get("absolute").getAsInt();
                    top = height.getAsJsonObject("max_inclusive").get("absolute").getAsInt();
                }
            }
            BY_ID.put(id, new OreGenerationSettings(settings, path, config.get("size").getAsInt(), count, bottom, top));
        }
    }

    static OreGenerationSettings get(String id) {
        return BY_ID.get(id);
    }

    int worldMin(World world) {
        return WorldData.absoluteY(minY, world);
    }

    int worldMax(World world) {
        return WorldData.absoluteY(maxY, world);
    }
}
