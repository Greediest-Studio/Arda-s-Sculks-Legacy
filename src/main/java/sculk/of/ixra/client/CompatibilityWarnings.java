package sculk.of.ixra.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import sculk.of.ixra.SculksOfArdaMod;
import sculk.of.ixra.compat.FfdCompatibility;
import java.util.ArrayList;
import java.util.List;

/** One dismissible warning dialog per launch, after all configuration warnings are known. */
@Mod.EventBusSubscriber(modid = SculksOfArdaMod.MODID, value = Side.CLIENT)
public final class CompatibilityWarnings {
    private static boolean shown;
    private CompatibilityWarnings() {}
    @SubscribeEvent public static void open(GuiOpenEvent event) {
        if (!shown && event.getGui() instanceof GuiMainMenu && !FfdCompatibility.warnings().isEmpty()) {
            shown = true;
            event.setGui(new WarningScreen(event.getGui(), FfdCompatibility.warnings()));
        }
    }
    public static final class WarningScreen extends GuiScreen {
        private final GuiScreen parent;
        private final List<String> messages;
        private final List<String> lines = new ArrayList<>();
        private int scroll;
        WarningScreen(GuiScreen parent, List<String> messages) { this.parent = parent; this.messages = messages; }
        @Override public void initGui() {
            buttonList.clear();
            lines.clear();
            for (String message : messages) { lines.addAll(fontRenderer.listFormattedStringToWidth(message, width - 50)); lines.add(""); }
            buttonList.add(new GuiButton(0, width / 2 - 100, height - 32, "继续"));
        }
        @Override protected void actionPerformed(GuiButton button) { mc.displayGuiScreen(parent); }
        @Override public void drawScreen(int x, int y, float ticks) {
            drawDefaultBackground();
            drawCenteredString(fontRenderer, "Arda's Sculks · FFD 配置警告", width / 2, 18, 0xFFCC66);
            int rows = Math.max(1, (height - 90) / 12);
            for (int i = 0; i < rows && i + scroll < lines.size(); i++) fontRenderer.drawStringWithShadow(lines.get(i + scroll), 25, 45 + i * 12, 0xFFFFFF);
            if (lines.size() > rows) drawCenteredString(fontRenderer, "鼠标滚轮查看更多", width / 2, height - 48, 0xAAAAAA);
            super.drawScreen(x, y, ticks);
        }
        @Override public void handleMouseInput() throws java.io.IOException {
            super.handleMouseInput();
            int wheel = org.lwjgl.input.Mouse.getEventDWheel();
            int rows = Math.max(1, (height - 90) / 12);
            if (wheel != 0) scroll = Math.max(0, Math.min(Math.max(0, lines.size() - rows), scroll + (wheel > 0 ? -3 : 3)));
        }
        @Override protected void keyTyped(char key, int code) { if (code == 1 || code == 28) Minecraft.getMinecraft().displayGuiScreen(parent); }
    }
}
