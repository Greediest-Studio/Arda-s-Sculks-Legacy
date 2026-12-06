package sculk.of.ixra.api;

import com.google.gson.JsonObject;
import java.util.*;

/** Original smithing definitions remain discoverable even when the FFD workstation is disabled. */
public final class LegacyProcessingRecipes {
    private static final Map<String, JsonObject> SMITHING = new LinkedHashMap<>();
    private LegacyProcessingRecipes() {}
    public static void retainSmithing(JsonObject definition) {
        SMITHING.put(definition.get("id").getAsString(), copy(definition));
    }
    /** Returns independent definitions; callers cannot mutate the stored registry. */
    public static Map<String, JsonObject> smithingDefinitions() {
        Map<String, JsonObject> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonObject> entry : SMITHING.entrySet()) result.put(entry.getKey(), copy(entry.getValue()));
        return Collections.unmodifiableMap(result);
    }
    private static JsonObject copy(JsonObject value) { return new com.google.gson.JsonParser().parse(value.toString()).getAsJsonObject(); }
}
