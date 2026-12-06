package sculk.of.ixra.world;

import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;

/** A camera-centred, emissive sphere using a panorama derived from the source sky atlas. */
@SideOnly(Side.CLIENT)
public final class SculkSkyRenderer extends IRenderHandler {
    public static final SculkSkyRenderer INSTANCE = new SculkSkyRenderer();
    public static final IRenderHandler CLOUDS = new IRenderHandler() {
        @Override public void render(float partialTicks, WorldClient world, Minecraft client) { }
    };
    private static final ResourceLocation TEXTURE = new ResourceLocation("sculks_of_arda:textures/csky_panorama.png");
    private static final int LONGITUDES = 128, LATITUDES = 64;
    private static final FloatBuffer SCRATCH = BufferUtils.createFloatBuffer(16);
    private int sphere = -1;

    private SculkSkyRenderer() { }

    @Override public void render(float partialTicks, WorldClient world, Minecraft client) {
        State state = new State();
        boolean modelPushed = false, texturePushed = false;
        try {
            // Units 1 and 2 contain the lightmap and material combiners. Neither
            // may tint the sky, even with no night vision or nearby light.
            for (int unit = 1; unit < 3; unit++) {
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + unit);
                GlStateManager.disableTexture2D();
            }
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.enableTexture2D();
            GlStateManager.matrixMode(GL11.GL_TEXTURE);
            GlStateManager.pushMatrix(); texturePushed = true;
            GlStateManager.loadIdentity();
            GlStateManager.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_REPLACE);
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.pushMatrix(); modelPushed = true;
            SCRATCH.clear(); GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, SCRATCH);
            // Retain rotation, removing eye-height, bobbing and third-person translation.
            SCRATCH.put(12, 0F); SCRATCH.put(13, 0F); SCRATCH.put(14, 0F);
            GL11.glLoadMatrix(SCRATCH);
            // The complete sphere stays within the sky's distance * 32 far plane.
            double radius = Math.max(1, client.gameSettings.renderDistanceChunks) * 16D;
            GlStateManager.scale(radius, radius, radius);
            GlStateManager.depthMask(false); GlStateManager.disableDepth();
            GlStateManager.disableLighting(); GlStateManager.disableFog();
            GlStateManager.disableAlpha(); GlStateManager.disableCull(); GlStateManager.disableBlend();
            GlStateManager.color(1F, 1F, 1F, 1F);
            client.getTextureManager().bindTexture(TEXTURE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            if (sphere < 0) buildSphere();
            GlStateManager.callList(sphere);
        } finally {
            if (modelPushed) { GlStateManager.matrixMode(GL11.GL_MODELVIEW); GlStateManager.popMatrix(); }
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            if (texturePushed) { GlStateManager.matrixMode(GL11.GL_TEXTURE); GlStateManager.popMatrix(); }
            state.restore();
        }
    }

    private void buildSphere() {
        sphere = GLAllocation.generateDisplayLists(1);
        // Vanilla also compiles its static sky into a display list. Build only
        // once, without per-frame trigonometry or vertex allocation.
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        try {
            GlStateManager.glNewList(sphere, GL11.GL_COMPILE);
            BufferBuilder buffer = Tessellator.getInstance().getBuffer();
            buffer.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_TEX);
            for (int latitude = 0; latitude < LATITUDES; latitude++) {
                double v0 = latitude / (double) LATITUDES, v1 = (latitude + 1D) / LATITUDES;
                for (int longitude = 0; longitude < LONGITUDES; longitude++) {
                    double u0 = longitude / (double) LONGITUDES, u1 = (longitude + 1D) / LONGITUDES;
                    vertex(buffer, u0, v0); vertex(buffer, u0, v1); vertex(buffer, u1, v1);
                    vertex(buffer, u0, v0); vertex(buffer, u1, v1); vertex(buffer, u1, v0);
                }
            }
            Tessellator.getInstance().draw();
            GlStateManager.glEndList();
        } finally { GL11.glPopClientAttrib(); }
    }

    private static void vertex(BufferBuilder buffer, double u, double v) {
        double longitude = u * Math.PI * 2D - Math.PI, latitude = Math.PI * (.5D - v);
        double horizontal = Math.cos(latitude);
        buffer.pos(horizontal * Math.sin(longitude), Math.sin(latitude), horizontal * Math.cos(longitude)).tex(u, v).endVertex();
    }

    private static final class State {
        final int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE), matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), depthWrite = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        final boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING), fog = GL11.glIsEnabled(GL11.GL_FOG);
        final boolean alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE), blend = GL11.glIsEnabled(GL11.GL_BLEND);
        final boolean[] textured = new boolean[3];
        final int[] bindings = new int[3];
        final float[] color = new float[4], textureCoordinates = new float[4];
        final int textureMode;

        State() {
            SCRATCH.clear(); GL11.glGetFloat(GL11.GL_CURRENT_COLOR, SCRATCH); SCRATCH.get(color);
            for (int unit = 0; unit < 3; unit++) {
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + unit);
                textured[unit] = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
                bindings[unit] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            }
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            textureMode = GL11.glGetTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE);
            SCRATCH.clear(); GL11.glGetFloat(GL11.GL_CURRENT_TEXTURE_COORDS, SCRATCH); SCRATCH.get(textureCoordinates);
            GlStateManager.setActiveTexture(active);
        }

        void restore() {
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, textureMode);
            // glTexCoord targets the primary unit and preserves all four components.
            // Core-profile renderers emulate this GL11 entry point; the legacy
            // GL13 four-component multitexture call can abort the entire JVM.
            GL11.glTexCoord4f(textureCoordinates[0], textureCoordinates[1], textureCoordinates[2], textureCoordinates[3]);
            for (int unit = 0; unit < 3; unit++) {
                GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + unit);
                GlStateManager.bindTexture(bindings[unit]);
                if (textured[unit]) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            }
            GlStateManager.depthMask(depthWrite);
            if (depth) GlStateManager.enableDepth(); else GlStateManager.disableDepth();
            if (lighting) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
            if (fog) GlStateManager.enableFog(); else GlStateManager.disableFog();
            if (alpha) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha();
            if (cull) GlStateManager.enableCull(); else GlStateManager.disableCull();
            if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
            GlStateManager.color(color[0], color[1], color[2], color[3]);
            GlStateManager.setActiveTexture(active);
            GlStateManager.matrixMode(matrixMode);
        }
    }
}
