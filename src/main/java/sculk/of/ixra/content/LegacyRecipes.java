package sculk.of.ixra.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.JsonContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.compat.FfdCompatibility;
import sculk.of.ixra.api.LegacyProcessingRecipes;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Furnace and FFD workstation recipes retain the original processing times. */
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID)
public final class LegacyRecipes {
    private static final List<FurnaceTime> FURNACE_TIMES = new ArrayList<>();
    private static final JsonObject LEGACY_NAMES = LegacyContent.read("identifier_mappings.json").getAsJsonObject();
    private static boolean initialized;

    private LegacyRecipes() {}

    public static void init() {
        if (initialized) return;
        for (JsonElement element : LegacyContent.read("processing_recipes.json").getAsJsonArray()) {
            JsonObject recipe = element.getAsJsonObject();
            String type = recipe.get("type").getAsString();
            if (type.equals("smithing_transform")) {
                LegacyProcessingRecipes.retainSmithing(recipe);
                if (FfdCompatibility.isDisabled("smithingTableMode")) continue;
            }
            if (!available(recipe)) continue;
            ItemStack output = stack(recipe.get("result"));
            int duration = LegacyContent.integer(recipe, "cookingtime", 200);
            float experience = LegacyContent.decimal(recipe, "experience", 0);
            if (duration < 1 || experience < 0 || !Float.isFinite(experience))
                throw new IllegalStateException("Invalid recipe timing " + recipe);
            if (type.equals("smelting") || type.equals("blasting") && FfdCompatibility.isDisabled("blastFurnaceMode")) {
                Ingredient input = ingredient(recipe.get("ingredient"));
                for (ItemStack match : input.getMatchingStacks()) GameRegistry.addSmelting(match, output, experience);
                FURNACE_TIMES.add(new FurnaceTime(input, duration));
            } else if (type.equals("blasting") || type.equals("smoking") || type.equals("stonecutting") || type.equals("campfire_cooking")) {
                registerWorkstation(type.toUpperCase(java.util.Locale.ROOT), recipe,
                        Arrays.asList(ingredient(recipe.get("ingredient"))), output, duration, experience, false);
            } else if (type.equals("smithing_transform")) {
                registerWorkstation("SMITHING", recipe,
                        Arrays.asList(ingredient(recipe.get("template")), ingredient(recipe.get("base")), ingredient(recipe.get("addition"))),
                        output, 1, experience, true);
            } else {
                throw new IllegalStateException("Unimplemented processing recipe type " + type);
            }
        }
        LegacyDrops.init();
        initialized = true;
    }

    public static ItemStack stack(JsonElement definition) {
        JsonObject object;
        if (definition.isJsonPrimitive()) {
            object = new JsonObject();
            object.addProperty("item", definition.getAsString());
        } else object = definition.getAsJsonObject();
        String name = object.has("item") ? object.get("item").getAsString() : object.get("id").getAsString();
        ItemStack result = FfdCompatibility.resolveStack(name, LegacyContent.integer(object, "count", 1),
                object.has("data") ? object.get("data").getAsInt() : null);
        if (result.isEmpty()) {
            if (LEGACY_NAMES.has(name)) {
                JsonObject mapped = LEGACY_NAMES.getAsJsonObject(name);
                Item legacy = ForgeRegistries.ITEMS.getValue(new ResourceLocation(mapped.get("item").getAsString()));
                if (legacy != null && legacy != Items.AIR) result = new ItemStack(legacy, 1, LegacyContent.integer(mapped, "data", 0));
            }
        }
        if (result.isEmpty()) throw new IllegalStateException("Unknown recipe/loot item " + name);
        result.setCount(LegacyContent.integer(object, "count", 1));
        if (object.has("nbt")) {
            try {
                net.minecraft.nbt.NBTTagCompound tag = result.hasTagCompound() ? result.getTagCompound().copy() : new net.minecraft.nbt.NBTTagCompound();
                tag.merge(JsonToNBT.getTagFromJson(object.get("nbt").getAsString()));
                result.setTagCompound(tag);
            }
            catch (NBTException exception) { throw new IllegalStateException("Invalid recipe NBT " + name, exception); }
        }
        return result;
    }

    private static boolean available(JsonElement definition) {
        if (definition.isJsonArray()) {
            for (JsonElement child : definition.getAsJsonArray()) if (!available(child)) return false;
        } else if (definition.isJsonObject()) {
            JsonObject object = definition.getAsJsonObject();
            if (object.has("item")) {
                String name = object.get("item").getAsString();
                if (name.startsWith("farmers_future_delight:") && FfdCompatibility.resolveItem(name).isEmpty()) return false;
                if (name.contains("netherite") && FfdCompatibility.isDisabled("netheriteMode")) return false;
            }
            for (Map.Entry<String, JsonElement> child : object.entrySet()) if (!available(child.getValue())) return false;
        }
        return true;
    }

    public static Ingredient ingredient(JsonElement definition) {
        if (definition == null) throw new IllegalStateException("Missing recipe ingredient");
        if (definition.isJsonArray()) {
            List<ItemStack> alternatives = new ArrayList<>();
            for (JsonElement element : definition.getAsJsonArray())
                alternatives.addAll(Arrays.asList(ingredient(element).getMatchingStacks()));
            if (alternatives.isEmpty()) throw new IllegalStateException("Empty recipe ingredient " + definition);
            return Ingredient.fromStacks(alternatives.toArray(new ItemStack[0]));
        }
        JsonObject object = definition.isJsonObject() ? definition.getAsJsonObject() : null;
        if (object != null && object.has("type")) {
            Ingredient ingredient = CraftingHelper.getIngredient(definition, new JsonContext(SculksOfArdaMod.MODID));
            if (ingredient.getMatchingStacks().length == 0)
                throw new IllegalStateException("Unresolved ore ingredient " + definition);
            return ingredient;
        }
        if (object != null && object.has("tag"))
            throw new IllegalStateException("Modern tag must be mapped by the resource converter " + definition);
        ItemStack match = stack(definition);
        // Modern item ingredients constrain the item identity, while damage is
        // a component. Legacy Ingredient compares metadata as well, so a worn
        // tool must use the wildcard unless the data was explicitly specified.
        if ((object == null || !object.has("data")) && match.isItemStackDamageable())
            match.setItemDamage(OreDictionary.WILDCARD_VALUE);
        return Ingredient.fromStacks(match);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerWorkstation(String type, JsonObject recipe, List<Ingredient> inputs,
                                             ItemStack output, int duration, float experience, boolean smithing) {
        try {
            Class<?> api = Class.forName("xy177.farmersfuturedelight.api.WorkstationRecipes");
            Class<? extends Enum> enumClass = (Class<? extends Enum>) Class.forName(api.getName() + "$Type");
            Object workstation = Enum.valueOf(enumClass, type);
            ResourceLocation id = new ResourceLocation(recipe.get("id").getAsString());
            if (smithing) {
                Class<?> assembler = Class.forName(api.getName() + "$Assembler");
                Method copyData = api.getMethod("copySmithingData", ItemStack.class, ItemStack.class);
                Object adapter = Proxy.newProxyInstance(assembler.getClassLoader(), new Class<?>[] {assembler}, (proxy, method, args) -> {
                    if (method.getName().equals("assemble")) {
                        List<ItemStack> actual = (List<ItemStack>) args[0];
                        return copyData.invoke(null, actual.get(1), output.copy());
                    }
                    if (method.getName().equals("toString")) return "ArdasSculksSmithing[" + id + "]";
                    if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                    if (method.getName().equals("equals")) return proxy == args[0];
                    throw new UnsupportedOperationException(method.toString());
                });
                api.getMethod("register", enumClass, ResourceLocation.class, List.class, assembler, int.class, float.class)
                        .invoke(null, workstation, id, inputs, adapter, duration, experience);
            } else {
                api.getMethod("register", enumClass, ResourceLocation.class, List.class, ItemStack.class, int.class, float.class)
                        .invoke(null, workstation, id, inputs, output, duration, experience);
            }
        } catch (ReflectiveOperationException exception) {
            Throwable cause = exception instanceof InvocationTargetException ? ((InvocationTargetException) exception).getCause() : exception;
            throw new IllegalStateException("FFD 1.6.1 workstation API failed for " + recipe.get("id"), cause);
        }
    }

    /** Used by the advanced furnace as well as the vanilla furnace adapter. */
    public static int cookingTime(ItemStack input, int fallback) {
        for (FurnaceTime recipe : FURNACE_TIMES) if (recipe.input.apply(input)) return recipe.ticks;
        return fallback;
    }

    @SubscribeEvent
    public static void furnaceTimes(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.START || event.world.isRemote || FURNACE_TIMES.isEmpty()) return;
        for (TileEntity tile : LoadedTileEntities.snapshot(event.world)) {
            if (!LoadedTileEntities.isAttached(event.world, tile)) continue;
            // Other mods' furnace subclasses retain control of their own speed.
            if (tile.getClass() != TileEntityFurnace.class) continue;
            TileEntityFurnace furnace = (TileEntityFurnace) tile;
            int duration = cookingTime(furnace.getStackInSlot(0), 200);
            if (furnace.getField(3) != duration) furnace.setField(3, duration);
        }
    }

    private static final class FurnaceTime {
        final Ingredient input;
        final int ticks;
        FurnaceTime(Ingredient input, int ticks) { this.input = input; this.ticks = ticks; }
    }
}
