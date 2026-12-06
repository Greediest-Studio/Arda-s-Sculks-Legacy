package sculk.of.ixra.client;

import com.google.gson.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.*;
import sculk.of.ixra.content.LegacyContent;
import sculk.of.ixra.content.LegacyMachines;

@SideOnly(Side.CLIENT)
public final class LegacyMachineScreen extends GuiContainer {
    private final LegacyMachines.MachineContainer machine;
    public LegacyMachineScreen(LegacyMachines.MachineContainer container) {
        super(container); machine = container;
        xSize = container.tile.layoutData().get("width").getAsInt(); ySize = container.tile.layoutData().get("height").getAsInt();
    }
    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) { drawDefaultBackground(); super.drawScreen(mouseX, mouseY, partialTicks); renderHoveredToolTip(mouseX, mouseY); }
    @Override protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) { fontRenderer.drawString(machine.tile.getDisplayName().getUnformattedText(), 8, 6, 0x404040); }
    @Override protected void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        GlStateManager.color(1, 1, 1, 1);
        JsonObject layout = machine.tile.layoutData();
        mc.getTextureManager().bindTexture(new ResourceLocation(layout.getAsJsonArray("texture").get(0).getAsString()));
        drawModalRectWithCustomSizedTexture(guiLeft, guiTop, 0, 0, xSize, ySize, xSize, ySize);
        if (layout.has("layers")) for (JsonElement element : layout.getAsJsonArray("layers")) {
            JsonObject layer = element.getAsJsonObject(); String texture = layer.get("texture").getAsString();
            if (texture.endsWith("furnaceongui.png") && machine.tile.burn <= 0) continue;
            int x = layer.get("x").getAsInt(), y = layer.get("y").getAsInt(), w = layer.get("width").getAsInt(), h = layer.get("height").getAsInt();
            mc.getTextureManager().bindTexture(new ResourceLocation(texture)); drawModalRectWithCustomSizedTexture(guiLeft + x, guiTop + y, 0, 0, w, h, w, h);
        }
    }
}
