package sculk.of.ixra.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraftforge.fml.client.CustomModLoadingErrorDisplayException;
import net.minecraft.client.gui.GuiErrorScreen;

/** Forge displays this as a configuration error instead of an unexplained loader crash. */
public final class CompatibilityLoadingError extends CustomModLoadingErrorDisplayException {
    private final String detail;
    public CompatibilityLoadingError(String detail) { this.detail = detail; }
    @Override public String getMessage() { return detail; }
    @Override public void initGui(GuiErrorScreen screen, FontRenderer font) {}
    @Override public void drawScreen(GuiErrorScreen screen, FontRenderer font, int mouseX, int mouseY, float partialTicks) {
        screen.drawCenteredString(font, "Arda's Sculks · FFD 配置错误", screen.width / 2, 35, 0xFF7777);
        int y = 65;
        for (String paragraph : detail.split("\n")) {
            for (String line : font.listFormattedStringToWidth(paragraph, screen.width - 50)) {
                font.drawStringWithShadow(line, 25, y, 0xFFFFFF); y += font.FONT_HEIGHT + 3;
            }
            y += 8;
        }
    }
}
