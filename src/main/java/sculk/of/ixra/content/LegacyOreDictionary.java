package sculk.of.ixra.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import org.apache.logging.log4j.LogManager;
import sculk.of.ixra.SculksOfArdaMod;

/** Adds audited AS equivalents to Forge's existing ingredient groups. */
public final class LegacyOreDictionary {
    private static final Pattern ORE_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");
    private static final Pattern OWN_ITEM = Pattern.compile("sculks_of_arda:[a-z0-9_./-]+");
    private LegacyOreDictionary() { }

    // Called in mod init, after item registration. In particular, do not move
    // manifest loading or OreDictionary access to a class initializer: Forge
    // seeds its vanilla entries the first time that class is initialized.
    public static synchronized void init() {
        List<Entry> entries = readEntries();
        int added = 0, present = 0, missing = 0;
        for (Entry entry : entries) {
            Item registered = ForgeRegistries.ITEMS.getValue(entry.item);
            Item own = LegacyContent.ITEMS.get(entry.item.getPath());
            if (registered == null || registered == Items.AIR || (own != null && own != registered)) {
                // Optional content may be absent in a modular installation.
                missing++;
                continue;
            }
            ItemStack stack = new ItemStack(registered, 1, entry.data);
            if (stack.isEmpty()) { missing++; continue; }
            boolean duplicate = false;
            for (ItemStack existing : OreDictionary.getOres(entry.ore, false)) {
                // Wildcard entries and metadata-zero entries are distinct.
                // itemMatches would incorrectly fold them into each other.
                if (!existing.isEmpty() && existing.getItem() == registered && existing.getMetadata() == entry.data) {
                    duplicate = true;
                    break;
                }
            }
            if (duplicate) { present++; continue; }
            OreDictionary.registerOre(entry.ore, stack);
            added++;
        }
        LogManager.getLogger("ArdaOreDictionary").info("AS ore dictionary: {} entries added, {} already present, {} absent optional items skipped",
                added, present, missing);
        share("sculkerite_ingot", "ingotSculkerite", "sculk_ingot");
        share("sculk_crystal", "gemSculkCrystal", "sculk_crystal");
        share("sculked_emerald", "gemSculkedEmerald", "sculked_emerald");
    }

    private static void share(String material, String ore, String item) {
        Item value=ForgeRegistries.ITEMS.getValue(new ResourceLocation("sculks_of_arda",item));
        if(value!=null && value!=Items.AIR) sculk.core.api.SculkMaterials.register(
                new ResourceLocation("sculk_core",material),ore,new ResourceLocation("sculks_of_arda",item),new ItemStack(value));
    }

    /** Validate the complete manifest before touching Forge's global lists. */
    private static List<Entry> readEntries() {
        JsonElement manifest = LegacyContent.read("ore_dictionary.json");
        if (!manifest.isJsonObject()) throw invalid("root must be an object");
        JsonArray definitions = array(manifest.getAsJsonObject(), "entries", "root");
        List<Entry> entries = new ArrayList<>();
        for (int index = 0; index < definitions.size(); index++) {
            String context = "entries[" + index + "]";
            JsonElement value = definitions.get(index);
            if (!value.isJsonObject()) throw invalid(context + " must be an object");
            JsonObject definition = value.getAsJsonObject();
            String ore = string(definition, "ore", context);
            if (!ORE_NAME.matcher(ore).matches() || ore.equals("Unknown"))
                throw invalid(context + ".ore has invalid ore dictionary syntax: " + ore);
            JsonArray items = array(definition, "items", context);
            for (int itemIndex = 0; itemIndex < items.size(); itemIndex++) {
                String itemContext = context + ".items[" + itemIndex + "]";
                JsonElement itemValue = items.get(itemIndex);
                if (!itemValue.isJsonObject()) throw invalid(itemContext + " must be an object");
                JsonObject itemDefinition = itemValue.getAsJsonObject();
                String item = string(itemDefinition, "item", itemContext);
                if (!OWN_ITEM.matcher(item).matches()) throw invalid(itemContext + ".item must be an AS registry ID: " + item);
                ResourceLocation id = new ResourceLocation(item);
                if (!SculksOfArdaMod.MODID.equals(id.getNamespace())) throw invalid(itemContext + ".item must belong to AS");
                int data = integer(itemDefinition, "data", 0, itemContext);
                if (data < 0 || data > 32767) throw invalid(itemContext + ".data must be 0..32767 (32767 is wildcard)");
                if (integer(itemDefinition, "count", 1, itemContext) != 1) throw invalid(itemContext + ".count must be 1");
                entries.add(new Entry(ore, id, data));
            }
        }
        return entries;
    }

    private static JsonArray array(JsonObject object, String key, String context) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() == 0)
            throw invalid(context + "." + key + " must be a nonempty array");
        return value.getAsJsonArray();
    }

    private static String string(JsonObject object, String key, String context) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isEmpty())
            throw invalid(context + "." + key + " must be a nonempty string");
        return value.getAsString();
    }

    private static int integer(JsonObject object, String key, int fallback, String context) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        if (!value.isJsonPrimitive()) throw invalid(context + "." + key + " must be an integer");
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (!primitive.isNumber()) throw invalid(context + "." + key + " must be an integer");
        try { return primitive.getAsBigDecimal().intValueExact(); }
        catch (ArithmeticException | NumberFormatException exception) { throw invalid(context + "." + key + " must be an integer"); }
    }

    private static IllegalStateException invalid(String reason) {
        return new IllegalStateException("Invalid AS ore_dictionary.json: " + reason);
    }

    private static final class Entry {
        final String ore;
        final ResourceLocation item;
        final int data;
        Entry(String ore, ResourceLocation item, int data) { this.ore = ore; this.item = item; this.data = data; }
    }
}
