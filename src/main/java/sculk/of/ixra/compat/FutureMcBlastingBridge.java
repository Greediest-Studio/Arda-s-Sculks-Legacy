package sculk.of.ixra.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.content.LegacyRecipes;
import xy177.farmersfuturedelight.common.FFDConfig;

/** Registers AS blasting once, before scripts, when FFD selects a Future MC furnace. */
public final class FutureMcBlastingBridge {
    private static final String NATIVE_RECIPES = "thedarkcolour.futuremc.recipe.furnace.BlastFurnaceRecipes";
    private static boolean initialized;

    private FutureMcBlastingBridge() { }

    /** Call during mod init after item registration, before post-init recipe scripts. */
    public static synchronized void init() {
        if (initialized) return;
        if (!usesFutureMcFurnace()) {
            initialized = true;
            return;
        }
        try {
            // In Future MC 0.2.21 this first completes the default ore/dust table.
            // Its postInit does not clear the table, so scripts can later remove ours.
            Class<?> api = Class.forName(NATIVE_RECIPES);
            Object manager = api.getField("INSTANCE").get(null);
            registerOnce(manager, LegacyContent.read("processing_recipes.json").getAsJsonArray());
        } catch (ClassNotFoundException | NoClassDefFoundError absent) {
            initialized = true;
            // Provider fixtures may expose only the block, without this optional API.
        } catch (ReflectiveOperationException failure) {
            Throwable cause = failure instanceof InvocationTargetException
                    ? ((InvocationTargetException) failure).getCause() : failure;
            throw new IllegalStateException("Future MC blasting recipe API changed", cause);
        }
    }

    private static void registerOnce(Object manager, JsonArray definitions) throws ReflectiveOperationException {
        if (initialized) return;
        initialized = true;
        if (!usesFutureMcFurnace()) return;
        Method addRecipe = manager.getClass().getMethod("addRecipe", Ingredient.class, ItemStack.class);
        for (JsonElement element : definitions) {
            JsonObject recipe = element.getAsJsonObject();
            if (!"blasting".equals(recipe.get("type").getAsString())) continue;
            Ingredient input = LegacyRecipes.ingredient(recipe.get("ingredient"));
            ItemStack output = LegacyRecipes.stack(recipe.get("result"));
            // The selected native furnace owns its fixed 100-tick processing time.
            // Its vanilla output slot uses the existing smelting registration for XP.
            addRecipe.invoke(manager, input, output.copy());
        }
    }

    private static boolean usesFutureMcFurnace() {
        if (FfdCompatibility.mode("blastFurnaceMode") != FFDConfig.FeatureMode.AUTO) return false;
        IBlockState selected = FfdCompatibility.effectiveState(FfdCompatibility.FFD + ":blast_furnace");
        ResourceLocation id = selected == null ? null : selected.getBlock().getRegistryName();
        return id != null && "futuremc".equals(id.getNamespace());
    }
}
