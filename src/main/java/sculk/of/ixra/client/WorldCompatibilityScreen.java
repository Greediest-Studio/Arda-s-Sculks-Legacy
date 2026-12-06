package sculk.of.ixra.client;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

/** A normal in-session error screen; returning never starts the rejected world. */
@SideOnly(Side.CLIENT)
public final class WorldCompatibilityScreen extends GuiScreen {
    private final String detail;
    public WorldCompatibilityScreen(String detail) { this.detail = detail; }
    public String getDetail() { return detail; }

    @Override public void initGui() {
        buttonList.clear();
        buttonList.add(new GuiButton(0, width / 2 - 100, height - 35, "返回菜单"));
    }

    @Override protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == 0) mc.displayGuiScreen(new GuiMainMenu());
    }

    @Override protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(new GuiMainMenu());
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, "Arda's Sculks · FFD 世界配置错误", width / 2, 20, 0xFF7777);
        int bodyWidth = Math.max(160, width - 40), y = 45;
        for (String paragraph : detail.split("\n")) {
            for (String line : fontRenderer.listFormattedStringToWidth(paragraph, bodyWidth)) {
                fontRenderer.drawStringWithShadow(line, 20, y, 0xFFFFFF);
                y += fontRenderer.FONT_HEIGHT + 2;
            }
            y += 3;
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
