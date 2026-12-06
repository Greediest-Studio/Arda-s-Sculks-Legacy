package sculk.of.ixra.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootEntry;
import net.minecraft.world.storage.loot.LootEntryTable;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.compat.FfdCompatibility;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Evaluates upstream block loot and appends its two global loot modifiers. */
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID)
public final class LegacyDrops {
    private static final JsonObject BLOCKS = LegacyContent.read("block_loot.json").getAsJsonObject();
    private static final LootCondition[] NO_CONDITIONS = new LootCondition[0];

    private LegacyDrops() {}

    public static void init() {
        for (String name : new String[] {"radioactive_warden", "sculk_creeper", "sculk_enderman", "sculk_fox", "sculk_skeleton", "shadow_hunter", "wardenloots"})
            LootTableList.register(new ResourceLocation(SculksOfArdaMod.MODID, "entities/" + name));
        LootTableList.register(new ResourceLocation("minecraft", "ancient_city_loot_2"));
        // Resolve every source drop during initialization: content omissions fail
        // visibly at startup instead of quietly deleting a player's mined item.
        for (Map.Entry<String, JsonElement> entry : BLOCKS.entrySet()) validate(effectiveTable(entry.getKey()));
    }

    /** Existing ores also remain mineable after a pack disables their optional material module. */
    public static JsonObject effectiveTable(String blockId) {
        JsonObject original = BLOCKS.getAsJsonObject(blockId);
        if (original == null) return null;
        boolean self = false;
        if (original.toString().contains("farmers_future_delight:raw_gold") && FfdCompatibility.oreDropsItself("gold")) self = true;
        if (original.toString().contains("farmers_future_delight:raw_iron") && FfdCompatibility.oreDropsItself("iron")) self = true;
        if (blockId.endsWith(":deep_granulite_amethys_ore") && FfdCompatibility.isDisabled("amethystMode")) self = true;
        if (blockId.endsWith(":deep_granulite_ancient_debris_ore") && FfdCompatibility.isDisabled("netheriteMode")) self = true;
        if (!self) return original;
        JsonObject result = new com.google.gson.JsonParser().parse(original.toString()).getAsJsonObject();
        replaceDrops(result, blockId);
        return result;
    }
    private static void replaceDrops(JsonElement value, String name) {
        if (value.isJsonArray()) { for (JsonElement child : value.getAsJsonArray()) replaceDrops(child, name); }
        else if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            if ("minecraft:item".equals(LegacyContent.text(object, "type", ""))) object.addProperty("name", name);
            for (Map.Entry<String, JsonElement> child : object.entrySet()) replaceDrops(child.getValue(), name);
        }
    }

    private static void validate(JsonElement value) {
        if (value.isJsonArray()) { for (JsonElement child : value.getAsJsonArray()) validate(child); return; }
        if (!value.isJsonObject()) return;
        JsonObject object = value.getAsJsonObject();
        if ("minecraft:item".equals(LegacyContent.text(object, "type", ""))) {
            JsonObject stack = new JsonObject(); stack.add("item", object.get("name"));
            LegacyRecipes.stack(stack);
        }
        for (Map.Entry<String, JsonElement> child : object.entrySet()) validate(child.getValue());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void harvest(BlockEvent.HarvestDropsEvent event) {
        ResourceLocation id = event.getState().getBlock().getRegistryName();
        if (id == null || !BLOCKS.has(id.toString())) return;
        List<ItemStack> drops = new ArrayList<>();
        evaluate(effectiveTable(id.toString()), event.getState(), event.getWorld().rand, event.getDropChance(), drops);
        event.getDrops().clear();
        event.getDrops().addAll(drops);
        // Apply survival at its original pool/function scope. Applying 1.12's
        // stack-wide dropChance afterwards would roll the same chance twice,
        // and would make a double slab drop either two items or none instead
        // of independently decaying both items.
        event.setDropChance(1);
    }

    private static void evaluate(JsonObject table, IBlockState state, Random random, float survival, List<ItemStack> drops) {
        if (!table.has("pools")) return;
        for (JsonElement poolElement : table.getAsJsonArray("pools")) {
            JsonObject pool = poolElement.getAsJsonObject();
            if (!conditions(pool, state, random, survival)) continue;
            int rolls = count(pool.get("rolls"), random, 1);
            for (int roll = 0; roll < rolls; roll++) {
                List<JsonObject> choices = new ArrayList<>(); int weight = 0;
                for (JsonElement entryElement : pool.getAsJsonArray("entries")) {
                    JsonObject entry = entryElement.getAsJsonObject();
                    if (!conditions(entry, state, random, survival)) continue;
                    choices.add(entry); weight += LegacyContent.integer(entry, "weight", 1);
                }
                if (weight <= 0) continue;
                int chosen = random.nextInt(weight);
                for (JsonObject entry : choices) {
                    chosen -= LegacyContent.integer(entry, "weight", 1);
                    if (chosen >= 0) continue;
                    String type = LegacyContent.text(entry, "type", "minecraft:item");
                    if (type.equals("minecraft:empty")) break;
                    if (!type.equals("minecraft:item")) throw new IllegalStateException("Unsupported source block loot entry " + type);
                    JsonObject definition = new JsonObject(); definition.add("item", entry.get("name"));
                    if (entry.has("data")) definition.add("data", entry.get("data"));
                    ItemStack stack = LegacyRecipes.stack(definition);
                    if (entry.has("functions")) for (JsonElement functionElement : entry.getAsJsonArray("functions")) {
                        JsonObject function = functionElement.getAsJsonObject();
                        if (!conditions(function, state, random, survival)) continue;
                        String name = function.get("function").getAsString();
                        if (name.equals("minecraft:set_count")) stack.setCount(count(function.get("count"), random, 1));
                        else if (name.equals("minecraft:explosion_decay")) {
                            int remaining = 0;
                            for (int item = 0; item < stack.getCount(); item++) if (random.nextFloat() <= survival) remaining++;
                            stack.setCount(remaining);
                        } else
                            throw new IllegalStateException("Unsupported source block loot function " + name);
                    }
                    if (!stack.isEmpty()) drops.add(stack);
                    break;
                }
            }
        }
    }

    private static int count(JsonElement value, Random random, int fallback) {
        if (value == null) return fallback;
        if (value.isJsonPrimitive()) return value.getAsInt();
        JsonObject range = value.getAsJsonObject();
        int minimum = LegacyContent.integer(range, "min", fallback), maximum = LegacyContent.integer(range, "max", minimum);
        if (maximum < minimum) throw new IllegalStateException("Reversed loot count " + range);
        return minimum + (maximum == minimum ? 0 : random.nextInt(maximum - minimum + 1));
    }

    private static boolean conditions(JsonObject object, IBlockState state, Random random, float survival) {
        if (!object.has("conditions")) return true;
        for (JsonElement element : object.getAsJsonArray("conditions")) {
            JsonObject condition = element.getAsJsonObject();
            String name = condition.get("condition").getAsString();
            if (name.equals("minecraft:survives_explosion")) {
                if (random.nextFloat() > survival) return false;
                continue;
            }
            if (!name.equals("minecraft:block_state_property")) throw new IllegalStateException("Unsupported source block loot condition " + name);
            ResourceLocation required = new ResourceLocation(condition.get("block").getAsString());
            if (!required.equals(state.getBlock().getRegistryName())) return false;
            JsonObject properties = condition.getAsJsonObject("properties");
            for (Map.Entry<String, JsonElement> property : properties.entrySet()) {
                IProperty<?> actual = null;
                for (IProperty<?> candidate : state.getPropertyKeys()) if (candidate.getName().equals(property.getKey())) actual = candidate;
                if (actual == null || !propertyValue(state, actual).equals(property.getValue().getAsString())) return false;
            }
        }
        return true;
    }

    private static <T extends Comparable<T>> String propertyValue(IBlockState state, IProperty<T> property) {
        return property.getName(state.getValue(property));
    }

    @SubscribeEvent
    public static void globalLoot(LootTableLoadEvent event) {
        String id = event.getName().toString();
        ResourceLocation additional = null;
        if (id.equals("farmers_future_delight:chests/ancient_city") || id.equals("minecraft:chests/ancient_city"))
            additional = new ResourceLocation("minecraft", "ancient_city_loot_2");
        if (id.equals("farmers_future_delight:entities/warden") || id.equals("minecraft:entities/warden"))
            additional = new ResourceLocation(SculksOfArdaMod.MODID, "entities/wardenloots");
        if (additional == null) return;
        String pool = "sculks_of_arda_additional_loot";
        if (event.getTable().getPool(pool) == null)
            event.getTable().addPool(new LootPool(new LootEntry[] {new LootEntryTable(additional, 1, 0, NO_CONDITIONS, pool)},
                    NO_CONDITIONS, new RandomValueRange(1), new RandomValueRange(0), pool));
    }
}
