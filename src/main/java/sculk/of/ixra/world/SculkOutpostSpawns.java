package sculk.of.ixra.world;

import com.google.gson.*;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/** AS outposts use FFD's configured raider provider and spawn table. */
final class SculkOutpostSpawns {
    private static boolean resolved;
    private static Method spawnTable;
    private SculkOutpostSpawns() { }

    @SuppressWarnings("unchecked")
    static List<Biome.SpawnListEntry> entries(EnumCreatureType type) {
        if (!resolved) {
            resolved = true;
            try {
                spawnTable = Class.forName("xy177.farmersfuturedelight.common.raid.RaiderSpawnConfiguration")
                        .getMethod("outpostSpawns", EnumCreatureType.class);
            } catch (ClassNotFoundException | NoSuchMethodException ignored) {
                // FFD versions predating configurable raiders may not expose
                // this optional API. An unregistered/disabled raider stays out.
            }
        }
        if (spawnTable != null) {
            try {
                List<Biome.SpawnListEntry> entries = (List<Biome.SpawnListEntry>) spawnTable.invoke(null, type);
                return entries == null ? Collections.emptyList() : entries;
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Cannot read FFD's configured outpost spawn table", exception);
            }
        }
        if (type != EnumCreatureType.MONSTER) return Collections.emptyList();
        EntityEntry entry = ForgeRegistries.ENTITIES.getValue(new ResourceLocation("farmers_future_delight:pillager"));
        if (entry == null || !EntityLiving.class.isAssignableFrom(entry.getEntityClass())) return Collections.emptyList();
        return Collections.singletonList(new Biome.SpawnListEntry(entry.getEntityClass().asSubclass(EntityLiving.class), 1, 1, 1));
    }

    static boolean isOutpostElement(String encoded) {
        if (encoded == null || encoded.isEmpty() || encoded.length() > 1048576) return false;
        try { return containsOutpost(new JsonParser().parse(encoded)); }
        catch (JsonParseException | IllegalStateException ignored) { return false; }
    }

    private static boolean containsOutpost(JsonElement element) {
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) if (containsOutpost(child)) return true;
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            JsonElement location = object.get("location");
            if (location != null && location.isJsonPrimitive()) {
                String id = location.getAsString();
                if ("sculks_of_arda:sculk_outpost".equals(id) || id.matches("sculks_of_arda:sculk_outpost_part_[0-9]+")) return true;
            }
            JsonElement children = object.get("elements");
            if (children != null && containsOutpost(children)) return true;
        }
        return false;
    }
}
