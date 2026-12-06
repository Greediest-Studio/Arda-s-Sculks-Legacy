package sculk.of.ixra.compat.jei;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mezz.jei.api.gui.IDrawableAnimated;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import sculk.of.ixra.content.LegacyMachineRecipes.Input;
import sculk.of.ixra.content.LegacyMachineRecipes.Kind;
import sculk.of.ixra.content.LegacyMachineRecipes.Recipe;

/** Presentation of the same immutable recipe that the corresponding tile executes. */
@SideOnly(Side.CLIENT)
public final class SculkMachineRecipe implements IRecipeWrapper {
    private final Recipe recipe;
    IDrawableAnimated progress;

    public SculkMachineRecipe(Recipe recipe) { this.recipe = recipe; }
    public Recipe getRecipe() { return recipe; }

    @Override public void getIngredients(IIngredients ingredients) {
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (Input input : recipe.getInputs()) inputs.add(input.getStacks());
        // Fuel and the reusable tool are inputs too, so JEI's Uses key finds
        // these operations while hovering coal, charcoal, a coal block or paxel.
        ingredients.setInputLists(VanillaTypes.ITEM, inputs);
        ingredients.setOutputs(VanillaTypes.ITEM, recipe.getOutputs());
    }

    @Override public void drawInfo(Minecraft minecraft, int width, int height, int mouseX, int mouseY) {
        boolean alloy = recipe.getKind() == Kind.ALLOY;
        if (progress != null) progress.draw(minecraft, alloy ? 68 : 76, alloy ? 43 : 25);
        String key = alloy ? "jei.sculks_of_arda.machine.time" : "jei.sculks_of_arda.machine.interval";
        String time = I18n.format(key, seconds(recipe.getDurationTicks()));
        minecraft.fontRenderer.drawString(time, Math.max(0, (width - minecraft.fontRenderer.getStringWidth(time)) / 2),
                height - 10, 0x606060);
        if (!alloy) minecraft.fontRenderer.drawSplitString(I18n.format("jei.sculks_of_arda.machine.top_output"),
                74, 51, 88, 0x606060);
    }

    @Override public List<String> getTooltipStrings(int mouseX, int mouseY) {
        boolean alloy = recipe.getKind() == Kind.ALLOY;
        if (alloy && inside(mouseX, mouseY, 66, 40, 27, 23))
            return Collections.singletonList(I18n.format("jei.sculks_of_arda.machine.liquids_swappable"));
        if (!alloy && inside(mouseX, mouseY, 72, 49, 92, 43))
            return Collections.singletonList(I18n.format("jei.sculks_of_arda.machine.top_output"));
        return Collections.emptyList();
    }

    static String seconds(int ticks) {
        return ticks % 20 == 0 ? Integer.toString(ticks / 20) : String.format(java.util.Locale.ROOT, "%.1f", ticks / 20.0D);
    }
    private static boolean inside(int x, int y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }
}
