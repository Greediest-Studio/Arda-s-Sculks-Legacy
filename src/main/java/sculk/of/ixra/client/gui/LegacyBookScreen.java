package sculk.of.ixra.client.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import sculk.of.ixra.content.LegacyContent;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Original eight guidebook screens, with their original images and labels. */
@SideOnly(Side.CLIENT)
public final class LegacyBookScreen extends GuiScreen {
    private static final JsonObject GUIDE = LegacyContent.read("gui.json").getAsJsonObject();
    private static final JsonObject PAGES = GUIDE.getAsJsonObject("pages");
    private final Map<String, EntityLivingBase> previews = new LinkedHashMap<>();
    private String pageName = GUIDE.get("initial").getAsString();
    private JsonObject page;
    private int left, top;

    public LegacyBookScreen() {}

    @Override
    public void initGui() {
        page = PAGES.getAsJsonObject(pageName);
        if (page == null) throw new IllegalStateException("Missing guidebook page " + pageName);
        left = (width - page.get("width").getAsInt()) / 2;
        top = (height - page.get("height").getAsInt()) / 2;
        buttonList.clear();
        int id = 0;
        for (JsonElement element : page.getAsJsonArray("buttons")) {
            JsonObject button = element.getAsJsonObject();
            buttonList.add(new ImageButton(id++, left + integer(button, "x"), top + integer(button, "y"), button));
        }
        previews.clear();
        for (JsonElement element : page.getAsJsonArray("previews")) {
            JsonObject preview = element.getAsJsonObject();
            String name = preview.get("entity").getAsString();
            Entity entity = EntityList.createEntityByIDFromName(new ResourceLocation(name), mc.world);
            if (!(entity instanceof EntityLivingBase)) throw new IllegalStateException("Missing guidebook entity " + name);
            previews.put(name, (EntityLivingBase) entity);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        for (JsonElement element : page.getAsJsonArray("images")) {
            JsonObject image = element.getAsJsonObject();
            mc.getTextureManager().bindTexture(new ResourceLocation(image.get("texture").getAsString()));
            int w = integer(image, "width"), h = integer(image, "height");
            Gui.drawScaledCustomSizeModalRect(left + integer(image, "x"), top + integer(image, "y"), 0, 0,
                    w, h, w, h, LegacyContent.integer(image, "textureWidth", w), LegacyContent.integer(image, "textureHeight", h));
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        for (JsonElement element : page.getAsJsonArray("labels")) {
            JsonObject label = element.getAsJsonObject();
            fontRenderer.drawString(I18n.format(label.get("key").getAsString()), left + integer(label, "x"),
                    top + integer(label, "y"), integer(label, "color"));
        }
        GlStateManager.disableBlend();
        for (JsonElement element : page.getAsJsonArray("previews")) {
            JsonObject preview = element.getAsJsonObject();
            int x = left + integer(preview, "x"), y = top + integer(preview, "y");
            GuiInventory.drawEntityOnScreen(x, y, integer(preview, "scale"), x - mouseX, y - 49 - mouseY,
                    previews.get(preview.get("entity").getAsString()));
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        JsonObject definition = page.getAsJsonArray("buttons").get(button.id).getAsJsonObject();
        if (definition.has("target")) {
            pageName = definition.get("target").getAsString();
            initGui();
        }
    }

    @Override
    protected void keyTyped(char character, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE || mc.gameSettings.keyBindInventory.isActiveAndMatches(key)) {
            mc.player.closeScreen();
            return;
        }
        super.keyTyped(character, key);
    }

    @Override public boolean doesGuiPauseGame() { return false; }
    private static int integer(JsonObject object, String name) { return object.get(name).getAsInt(); }

    private static final class ImageButton extends GuiButton {
        private final ResourceLocation texture, hoveredTexture;
        ImageButton(int id, int x, int y, JsonObject definition) {
            super(id, x, y, integer(definition, "width"), integer(definition, "height"), "");
            texture = new ResourceLocation(definition.get("texture").getAsString());
            hoveredTexture = new ResourceLocation(definition.get("hovered").getAsString());
        }

        @Override public void drawButton(Minecraft client, int mouseX, int mouseY, float partialTicks) {
            if (!visible) return;
            hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
            client.getTextureManager().bindTexture(hovered ? hoveredTexture : texture);
            GlStateManager.color(1, 1, 1, 1);
            Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, width, height, width, height);
        }
    }
}
