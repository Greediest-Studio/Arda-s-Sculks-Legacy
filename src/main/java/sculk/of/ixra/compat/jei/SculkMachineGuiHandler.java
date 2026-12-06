package sculk.of.ixra.compat.jei;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.gui.IAdvancedGuiHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;
import sculk.of.ixra.client.LegacyMachineScreen;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.content.LegacyMachines;

/** Instance-aware routing: both machines share a GUI class, but not a JEI category. */
@SideOnly(Side.CLIENT)
public final class SculkMachineGuiHandler implements IAdvancedGuiHandler<LegacyMachineScreen> {
    private IJeiRuntime runtime;
    void setRuntime(IJeiRuntime runtime) { this.runtime = runtime; }
    @Override public Class<LegacyMachineScreen> getGuiContainerClass() { return LegacyMachineScreen.class; }

    @Override public List<Rectangle> getGuiExtraAreas(LegacyMachineScreen screen) {
        LegacyMachines.InventoryTile tile = tile(screen);
        if (tile == null) return Collections.emptyList();
        JsonObject layout = tile.layoutData();
        List<Rectangle> extra = new ArrayList<>();
        int width = layout.get("width").getAsInt(), height = layout.get("height").getAsInt();
        int left = screen.getGuiLeft(), top = screen.getGuiTop();
        if (layout.has("layers")) for (JsonElement element : layout.getAsJsonArray("layers")) {
            JsonObject layer = element.getAsJsonObject();
            int x = layer.get("x").getAsInt(), y = layer.get("y").getAsInt();
            int w = layer.get("width").getAsInt(), h = layer.get("height").getAsInt();
            if (x < 0 || y < 0 || x + w > width || y + h > height) extra.add(new Rectangle(left + x, top + y, w, h));
        }
        return extra;
    }

    @Override @Nullable public Object getIngredientUnderMouse(LegacyMachineScreen screen, int mouseX, int mouseY) {
        if (!isRecipeArea(screen, mouseX, mouseY)) return null;
        String uid = categoryFor(tile(screen));
        Item item = LegacyContent.ITEMS.get(SculkJeiPlugin.ADVANCED_FURNACE.equals(uid) ? "advanced_furnace" : "deepslate_dispenser");
        return item == null ? null : new ItemStack(item);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (runtime == null || !(event.getGui() instanceof LegacyMachineScreen)
                || Mouse.getEventButton() != 0 || !Mouse.getEventButtonState()) return;
        LegacyMachineScreen screen = (LegacyMachineScreen) event.getGui();
        Minecraft minecraft = Minecraft.getMinecraft();
        int x = Mouse.getEventX() * screen.width / minecraft.displayWidth;
        int y = screen.height - Mouse.getEventY() * screen.height / minecraft.displayHeight - 1;
        if (!isRecipeArea(screen, x, y)) return;
        String uid = categoryFor(tile(screen));
        if (uid == null) return;
        event.setCanceled(true);
        runtime.getRecipesGui().showCategories(Collections.singletonList(uid));
    }

    @SubscribeEvent public void tooltip(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (runtime == null || !(event.getGui() instanceof LegacyMachineScreen)) return;
        LegacyMachineScreen screen = (LegacyMachineScreen) event.getGui();
        if (!isRecipeArea(screen, event.getMouseX(), event.getMouseY())) return;
        GuiUtils.drawHoveringText(ItemStack.EMPTY,
                Collections.singletonList(I18n.format("jei.sculks_of_arda.machine.show_recipes")),
                event.getMouseX(), event.getMouseY(), screen.width, screen.height, -1, Minecraft.getMinecraft().fontRenderer);
    }

    @Nullable public static String categoryFor(@Nullable LegacyMachines.InventoryTile tile) {
        if (tile instanceof LegacyMachines.AlloyTile) return SculkJeiPlugin.ADVANCED_FURNACE;
        if (tile instanceof LegacyMachines.CrafterTile) return SculkJeiPlugin.RESIN_DISTRIBUTOR;
        return null;
    }

    public static boolean isRecipeArea(LegacyMachineScreen screen, int mouseX, int mouseY) {
        LegacyMachines.InventoryTile tile = tile(screen);
        String uid = categoryFor(tile);
        if (uid == null) return false;
        int x = mouseX - screen.getGuiLeft();
        int y = mouseY - screen.getGuiTop();
        if (SculkJeiPlugin.ADVANCED_FURNACE.equals(uid))
            return new Rectangle(103, 61, 22, 16).contains(x, y) || new Rectangle(-86, 6, 76, 94).contains(x, y);
        return new Rectangle(121, 54, 45, 24).contains(x, y) || new Rectangle(-84, 4, 76, 94).contains(x, y);
    }

    @Nullable private static LegacyMachines.InventoryTile tile(LegacyMachineScreen screen) {
        return screen.inventorySlots instanceof LegacyMachines.MachineContainer
                ? ((LegacyMachines.MachineContainer) screen.inventorySlots).tile : null;
    }
}
