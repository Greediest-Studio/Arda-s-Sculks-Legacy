package sculk.of.ixra.compat;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import sculk.of.ixra.SculksOfArdaMod;
import xy177.farmersfuturedelight.api.WorkstationRecipes;
import xy177.farmersfuturedelight.common.FFDConfig;

/** Projects the selected Future MC table's current two-input recipes into the three-slot UI. */
public final class FutureMcSmithingBridge {
    private static final String NATIVE_RECIPES = "thedarkcolour.futuremc.recipe.smithing.SmithingRecipes";
    private static final Set<ResourceLocation> BRIDGED = new LinkedHashSet<>();

    private FutureMcSmithingBridge() { }

    /** Refresh on both logical sides before opening the external table, after scripts have run. */
    public static synchronized void refresh() {
        if (!usesFutureMcTable()) {
            clearBridge();
            return;
        }
        try {
            Class<?> api = Class.forName(NATIVE_RECIPES);
            Object manager = api.getField("INSTANCE").get(null);
            Object recipes = api.getMethod("getRecipes").invoke(manager);
            if (!(recipes instanceof Collection<?>))
                throw new IllegalStateException("Future MC smithing recipe list is not a collection");
            sync((Collection<?>) recipes);
        } catch (ClassNotFoundException | NoClassDefFoundError absent) {
            // A provider fixture can expose the block without shipping Future MC's API.
            clearBridge();
        } catch (ReflectiveOperationException | ClassCastException failure) {
            Throwable cause = failure instanceof InvocationTargetException
                    ? ((InvocationTargetException) failure).getCause() : failure;
            throw new IllegalStateException("Future MC smithing recipe API changed", cause);
        }
    }

    private static boolean usesFutureMcTable() {
        if (FfdCompatibility.mode("smithingTableMode") != FFDConfig.FeatureMode.AUTO) return false;
        IBlockState selected = FfdCompatibility.effectiveState(FfdCompatibility.FFD + ":smithing_table");
        ResourceLocation id = selected == null ? null : selected.getBlock().getRegistryName();
        return id != null && "futuremc".equals(id.getNamespace());
    }

    private static void clearBridge() {
        for (ResourceLocation id : BRIDGED) WorkstationRecipes.remove(WorkstationRecipes.Type.SMITHING, id);
        BRIDGED.clear();
    }

    private static void sync(Collection<?> recipes) throws ReflectiveOperationException {
        // Read the complete current table before changing FFD's registry. In particular,
        // never cache the nine built-in recipes or restore recipes removed by a script.
        List<NativeRecipe> snapshot = new ArrayList<>();
        int index = 0;
        for (Object recipe : new ArrayList<>(recipes)) {
            Class<?> type = recipe.getClass();
            Ingredient base = (Ingredient) type.getMethod("getInput").invoke(recipe);
            Ingredient addition = (Ingredient) type.getMethod("getMaterial").invoke(recipe);
            ItemStack output = (ItemStack) type.getMethod("getOutput").invoke(recipe);
            if (base == null || addition == null || output == null)
                throw new IllegalStateException("Future MC smithing recipe contains null values");
            if (!output.isEmpty()) snapshot.add(new NativeRecipe(index, base, addition, output.copy()));
            index++;
        }
        replaceBridge(snapshot);
    }

    private static void replaceBridge(List<NativeRecipe> recipes) {
        clearBridge();
        // Future MC picks the first match; FFD picks the last. Reverse registration
        // preserves the native table's precedence even for overlapping script recipes.
        for (int index = recipes.size() - 1; index >= 0; index--) {
            NativeRecipe recipe = recipes.get(index);
            ResourceLocation id = new ResourceLocation(SculksOfArdaMod.MODID,
                    "futuremc_smithing/" + recipe.index);
            WorkstationRecipes.register(WorkstationRecipes.Type.SMITHING, id,
                    Arrays.asList(Ingredient.EMPTY, recipe.base, recipe.addition),
                    inputs -> assembleNative(inputs.get(1), recipe.output), 1, 0.0F);
            BRIDGED.add(id);
        }
    }

    private static ItemStack assembleNative(ItemStack base, ItemStack output) {
        ItemStack result = output.copy();
        // Match Future MC 0.2.21 SmithingContainer.updateResult exactly: the base's
        // tag replaces the output tag, and durability transfers only between tools.
        // WorkstationRecipes already passes copies of the inputs to this assembler.
        result.setTagCompound(base.getTagCompound());
        if (base.isItemStackDamageable() && result.isItemStackDamageable())
            result.setItemDamage(base.getItemDamage());
        return result;
    }

    private static final class NativeRecipe {
        final int index;
        final Ingredient base;
        final Ingredient addition;
        final ItemStack output;

        NativeRecipe(int index, Ingredient base, Ingredient addition, ItemStack output) {
            this.index = index;
            this.base = base;
            this.addition = addition;
            this.output = output;
        }
    }
}
