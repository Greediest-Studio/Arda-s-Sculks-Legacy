package sculk.of.ixra.compat.jei;

import java.util.List;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IDrawableAnimated;
import mezz.jei.api.gui.IDrawableStatic;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.content.LegacyMachineRecipes.Input;
import sculk.of.ixra.content.LegacyMachineRecipes.Kind;
import sculk.of.ixra.content.LegacyMachineRecipes.Recipe;
import sculk.of.ixra.content.LegacyMachineRecipes.Role;

@SideOnly(Side.CLIENT)
public final class SculkMachineCategory implements IRecipeCategory<SculkMachineRecipe> {
    private final Kind kind;
    private final IGuiHelper helper;
    private final IDrawable background, icon, slot, arrow;
    private final IDrawableStatic progressTexture;
    private final IDrawableAnimated flame;

    public SculkMachineCategory(IGuiHelper helper, Kind kind) {
        this.kind = kind;
        this.helper = helper;
        background = helper.createBlankDrawable(164, 112);
        Item machine = LegacyContent.ITEMS.get(kind == Kind.ALLOY ? "advanced_furnace" : "deepslate_dispenser");
        icon = machine == null ? null : helper.createDrawableIngredient(new ItemStack(machine));
        slot = helper.getSlotDrawable();
        ResourceLocation furnace = new ResourceLocation("minecraft", "textures/gui/container/furnace.png");
        arrow = helper.createDrawable(furnace, 79, 34, 24, 17);
        progressTexture = helper.createDrawable(furnace, 176, 14, 24, 17);
        flame = helper.createAnimatedDrawable(helper.createDrawable(furnace, 176, 0, 14, 14),
                500, IDrawableAnimated.StartDirection.TOP, true);
    }

    @Override public String getUid() { return kind == Kind.ALLOY ? SculkJeiPlugin.ADVANCED_FURNACE : SculkJeiPlugin.RESIN_DISTRIBUTOR; }
    @Override public String getTitle() { return I18n.format("tile.sculks_of_arda." + (kind == Kind.ALLOY ? "advanced_furnace" : "deepslate_dispenser") + ".name"); }
    @Override public String getModName() { return "Arda's Sculks Legacy"; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override public void drawExtras(Minecraft minecraft) {
        GlStateManager.color(1F, 1F, 1F, 1F);
        if (kind == Kind.ALLOY) {
            // The two liquids meet above the consumed reagent. Slots and
            // arrows use native Minecraft/JEI artwork at their original scale.
            Gui.drawRect(12, 25, 14, 32, 0xffa0a0a0); Gui.drawRect(48, 25, 50, 32, 0xffa0a0a0);
            Gui.drawRect(12, 31, 50, 33, 0xffa0a0a0); Gui.drawRect(30, 32, 32, 40, 0xffa0a0a0);
            arrow.draw(minecraft, 68, 43);
            flame.draw(minecraft, 24, 62);
            minecraft.fontRenderer.drawString(I18n.format("jei.sculks_of_arda.machine.fuel"), 44, 82, 0x606060);
        } else arrow.draw(minecraft, 76, 25);
    }

    @Override public void setRecipe(IRecipeLayout layout, SculkMachineRecipe wrapper, IIngredients ingredients) {
        Recipe recipe = wrapper.getRecipe();
        List<Input> inputs = recipe.getInputs();
        IGuiItemStackGroup stacks = layout.getItemStacks();
        List<List<ItemStack>> inputStacks = ingredients.getInputs(VanillaTypes.ITEM);
        for (int index = 0; index < inputs.size(); index++) {
            int[] position = inputPosition(inputs.get(index).getSlot());
            init(stacks, index, true, position[0], position[1]);
            stacks.set(index, inputStacks.get(index));
        }
        List<List<ItemStack>> outputStacks = ingredients.getOutputs(VanillaTypes.ITEM);
        for (int index = 0; index < outputStacks.size(); index++) {
            init(stacks, inputs.size() + index, false, kind == Kind.ALLOY ? 104 + index * 36 : 124, kind == Kind.ALLOY ? 42 : 24);
            stacks.set(inputs.size() + index, outputStacks.get(index));
        }
        wrapper.progress = helper.createAnimatedDrawable(progressTexture, Math.max(1, recipe.getDurationTicks()),
                IDrawableAnimated.StartDirection.LEFT, false);
        stacks.addTooltipCallback((index, input, ingredient, tooltip) -> {
            if (input && index < inputs.size()) {
                Input role = inputs.get(index);
                if (role.getRole() == Role.FUEL) {
                    tooltip.add(TextFormatting.GRAY + I18n.format("jei.sculks_of_arda.machine.fuel_time", SculkMachineRecipe.seconds(role.getFuelTicks(ingredient))));
                } else if (!role.isConsumed()) {
                    tooltip.add(TextFormatting.GRAY + I18n.format("jei.sculks_of_arda.machine.reusable_tool"));
                } else {
                    tooltip.add(TextFormatting.GRAY + I18n.format("jei.sculks_of_arda.machine.consumed", role.getCount()));
                }
                if (role.getRole() == Role.LIQUID && recipe.isLiquidOrderIndependent())
                    tooltip.add(TextFormatting.GRAY + I18n.format("jei.sculks_of_arda.machine.liquids_swappable"));
            } else if (kind == Kind.ALLOY && index == inputs.size() + 1) {
                tooltip.add(TextFormatting.GRAY + I18n.format("jei.sculks_of_arda.machine.returned_buckets"));
            } else if (kind == Kind.RESIN) {
                tooltip.add(TextFormatting.GRAY + I18n.format("jei.sculks_of_arda.machine.top_output"));
            }
        });
    }

    private void init(IGuiItemStackGroup stacks, int index, boolean input, int x, int y) {
        stacks.init(index, input, x, y);
        stacks.setBackground(index, slot);
    }

    private int[] inputPosition(int index) {
        if (kind == Kind.ALLOY) {
            switch (index) {
                case 0: return new int[]{4, 6};
                case 1: return new int[]{40, 6};
                case 2: return new int[]{22, 78};
                case 3: return new int[]{22, 42};
                default: throw new IllegalArgumentException("Unexpected alloy input slot " + index);
            }
        }
        if (index >= 0 && index < 9) return new int[]{6 + index % 3 * 18, 6 + index / 3 * 18};
        if (index == 9) return new int[]{6, 78};
        if (index == 10) return new int[]{42, 78};
        throw new IllegalArgumentException("Unexpected resin input slot " + index);
    }
}
