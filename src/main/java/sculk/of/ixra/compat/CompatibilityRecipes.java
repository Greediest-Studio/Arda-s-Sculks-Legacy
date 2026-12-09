package sculk.of.ixra.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.JsonUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.common.crafting.IConditionFactory;
import net.minecraftforge.common.crafting.IIngredientFactory;
import net.minecraftforge.common.crafting.JsonContext;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.registries.IForgeRegistryModifiable;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.content.MoltenBuckets;

/** Forge evaluates these factories after item registration and before postInit. */
@Mod.EventBusSubscriber(modid = "sculks_of_arda")
public final class CompatibilityRecipes {
    private CompatibilityRecipes() { }

    private static ItemStack resolve(JsonObject json) {
        String id = JsonUtils.getString(json, "item");
        int count = JsonUtils.getInt(json, "count", 1);
        Integer data = json.has("data") ? JsonUtils.getInt(json, "data") : null;
        if (count < 1) throw new JsonSyntaxException("Compatible ingredient count must be positive: " + id);
        ItemStack stack = FfdCompatibility.resolveStack(id, count, data);
        if (!stack.isEmpty() && data == null && stack.isItemStackDamageable())
            stack.setItemDamage(OreDictionary.WILDCARD_VALUE);
        return stack;
    }

    private static void alternatives(JsonElement definition, List<ItemStack> matches) {
        if (definition.isJsonArray()) {
            for (JsonElement child : definition.getAsJsonArray()) alternatives(child, matches);
            return;
        }
        if (!definition.isJsonObject()) throw new JsonSyntaxException("Compatible ingredient must be an object or alternatives");
        JsonObject json = definition.getAsJsonObject();
        if (json.has("choices")) {
            alternatives(JsonUtils.getJsonArray(json, "choices"), matches);
            return;
        }
        ItemStack stack = resolve(json);
        if (!stack.isEmpty()) matches.add(stack);
    }

    private static boolean available(JsonElement definition) {
        List<ItemStack> matches = new ArrayList<>();
        alternatives(definition, matches);
        return !matches.isEmpty();
    }

    /** FFD creates these recipes from explicit user ingredient rules at NORMAL. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void filterFlowerRecipes(RegistryEvent.Register<IRecipe> event) {
        if (!FfdCompatibility.isDisabled("flowersMode") && !FfdCompatibility.isDisabled("suspiciousStewMode")) return;
        List<ResourceLocation> remove = new ArrayList<>();
        for (IRecipe recipe : event.getRegistry().getValuesCollection()) {
            ResourceLocation id = recipe.getRegistryName();
            if (id == null || !id.getNamespace().equals("farmers_future_delight")
                    || !id.getPath().startsWith("suspicious_stew_from_")) continue;
            boolean ownFlower = false;
            for (Ingredient ingredient : recipe.getIngredients()) for (ItemStack stack : ingredient.getMatchingStacks()) {
                if (stack.isEmpty() || stack.getItem().getRegistryName() == null) continue;
                ResourceLocation item = stack.getItem().getRegistryName();
                JsonObject definition = LegacyContent.DEFINITIONS.get(item.getPath());
                if (item.getNamespace().equals("sculks_of_arda") && definition != null
                        && "FlowerBlock".equals(LegacyContent.text(definition, "base", ""))) ownFlower = true;
            }
            if (ownFlower) remove.add(id);
        }
        if (remove.isEmpty()) return;
        if (!(event.getRegistry() instanceof IForgeRegistryModifiable))
            throw new IllegalStateException("Forge recipe registry cannot filter disabled AS flower recipes");
        IForgeRegistryModifiable<IRecipe> registry = (IForgeRegistryModifiable<IRecipe>) event.getRegistry();
        for (ResourceLocation id : remove) registry.remove(id);
    }

    /** Keeps the effective external ItemStack's exact metadata, including variants. */
    public static final class IngredientFactory implements IIngredientFactory {
        public IngredientFactory() { }

        @Override public Ingredient parse(JsonContext context, JsonObject json) {
            List<ItemStack> matches = new ArrayList<>();
            alternatives(json, matches);
            if (matches.isEmpty())
                throw new JsonSyntaxException("Unresolved compatible ingredient; its recipe must have an availability condition: " + json);
            return Ingredient.fromStacks(matches.toArray(new ItemStack[0]));
        }
    }

    /** Recipe JSON conditions run before Forge parses any of its ingredients. */
    public static final class ConditionFactory implements IConditionFactory {
        public ConditionFactory() { }

        @Override public BooleanSupplier parse(JsonContext context, JsonObject json) {
            JsonArray requirements = JsonUtils.getJsonArray(json, "ingredients");
            return () -> {
                if (json.has("resultItem") && MoltenBuckets.disablesRawBucket(JsonUtils.getString(json, "resultItem"))) return false;
                for (JsonElement requirement : requirements) if (!available(requirement)) return false;
                return true;
            };
        }
    }
}
