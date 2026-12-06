package sculk.of.ixra.compat.jei;

import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.content.LegacyMachineRecipes;
import sculk.of.ixra.content.LegacyMachineRecipes.Kind;
import sculk.of.ixra.content.LegacyMachineRecipes.Recipe;

/** Loaded by JEI's client plugin discovery only; common mod code never links JEI. */
@JEIPlugin
@SideOnly(Side.CLIENT)
public final class SculkJeiPlugin implements IModPlugin {
    public static final String ADVANCED_FURNACE = "sculks_of_arda.advanced_furnace";
    public static final String RESIN_DISTRIBUTOR = "sculks_of_arda.resin_distributor";
    private final SculkMachineGuiHandler gui = new SculkMachineGuiHandler();
    private boolean eventsRegistered;

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new SculkMachineCategory(registration.getJeiHelpers().getGuiHelper(), Kind.ALLOY),
                new SculkMachineCategory(registration.getJeiHelpers().getGuiHelper(), Kind.RESIN));
    }

    @Override public void register(IModRegistry registry) {
        registry.addRecipes(wrap(LegacyMachineRecipes.alloy()), ADVANCED_FURNACE);
        registry.addRecipes(wrap(LegacyMachineRecipes.resin()), RESIN_DISTRIBUTOR);
        catalyst(registry, "advanced_furnace", ADVANCED_FURNACE);
        catalyst(registry, "advanced_furnace_on", ADVANCED_FURNACE);
        catalyst(registry, "deepslate_dispenser", RESIN_DISTRIBUTOR);
        registry.addAdvancedGuiHandlers(gui);
    }

    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        gui.setRuntime(runtime);
        if (!eventsRegistered) {
            MinecraftForge.EVENT_BUS.register(gui);
            eventsRegistered = true;
        }
    }

    private static List<SculkMachineRecipe> wrap(List<Recipe> recipes) {
        List<SculkMachineRecipe> wrapped = new ArrayList<>();
        for (Recipe recipe : recipes) wrapped.add(new SculkMachineRecipe(recipe));
        return wrapped;
    }

    private static void catalyst(IModRegistry registry, String name, String uid) {
        Item item = LegacyContent.ITEMS.get(name);
        if (item == null) return;
        ItemStack stack = new ItemStack(item);
        if (!stack.isEmpty()) registry.addRecipeCatalyst(stack, uid);
    }
}
