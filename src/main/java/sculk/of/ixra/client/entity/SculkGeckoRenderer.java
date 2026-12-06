package sculk.of.ixra.client.entity;

import java.nio.FloatBuffer;
import javax.vecmath.Vector3f;
import javax.vecmath.Vector4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.entity.EntityLiving;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.EnumHandSide;
import net.minecraft.item.ItemStack;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import sculk.of.ixra.entity.SculkGeoAnimated;
import sculk.of.ixra.world.LegacyWorld;
import sculk.core.world.SculkWorldProvider;
import software.bernie.geckolib3.geo.render.built.GeoBone;
import software.bernie.geckolib3.geo.render.built.GeoCube;
import software.bernie.geckolib3.geo.render.built.GeoModel;
import software.bernie.geckolib3.geo.render.built.GeoQuad;
import software.bernie.geckolib3.geo.render.built.GeoVertex;
import software.bernie.geckolib3.renderers.geo.GeoEntityRenderer;
import software.bernie.geckolib3.renderers.geo.GeoLayerRenderer;
import software.bernie.geckolib3.core.util.Color;

/** Draws the evaluated native/FFD/Gecko pose; material passes never advance it. */
public final class SculkGeckoRenderer<T extends EntityLiving & SculkGeoAnimated> extends GeoEntityRenderer<T> {
    // Explicit vertex attributes also work with shader packs which ignore
    // fixed-function current color and secondary texture coordinates.
    private static final VertexFormat ENTITY_FORMAT = new VertexFormat()
            .addElement(DefaultVertexFormats.POSITION_3F).addElement(DefaultVertexFormats.COLOR_4UB)
            .addElement(DefaultVertexFormats.TEX_2F).addElement(DefaultVertexFormats.TEX_2S)
            .addElement(DefaultVertexFormats.NORMAL_3B).addElement(DefaultVertexFormats.PADDING_1B);
    private final float size;
    private final float deathRotation;
    private final boolean slime;
    private final FloatBuffer materialColor = BufferUtils.createFloatBuffer(16);
    private boolean bodyEmissionEnabled = true;

    public SculkGeckoRenderer(RenderManager manager, String file, float size) {
        super(manager, new SculkGeckoModel<T>(file));
        this.size = size;
        slime = "sculkslime".equals(file);
        deathRotation = "sculkgolembossreloaded".equals(file) || "sculkcreaking".equals(file)
                || "shadowhunter".equals(file) ? 0F : 90F;
        shadowSize = "radioactivewarden".equals(file) ? 1.1F : "shadowhunter".equals(file) ? .8F : .5F;
        if ("sculkskeleton".equals(file)) addLayer(new SkeletonHeldItemLayer());
    }

    public SculkGeckoModel<T> getSculkModel() { return (SculkGeckoModel<T>) modelProvider; }
    public void setBodyEmissionEnabled(boolean enabled) { bodyEmissionEnabled = enabled; }
    public boolean isBodyEmissionEnabled() { return bodyEmissionEnabled; }

    /** The same posed native arm and item transform used by RenderSkeleton. */
    private final class SkeletonHeldItemLayer extends GeoLayerRenderer<T> {
        SkeletonHeldItemLayer() { super(SculkGeckoRenderer.this); }
        @Override public boolean shouldCombineTextures() { return false; }
        @Override public void render(T entity, float swing, float amount, float partial,
                float age, float yaw, float pitch, Color color) {
            if (entity.isInvisible()) return;
            boolean right = entity.getPrimaryHand() == EnumHandSide.RIGHT;
            renderHeld(entity, right ? entity.getHeldItemMainhand() : entity.getHeldItemOffhand(), EnumHandSide.RIGHT);
            renderHeld(entity, right ? entity.getHeldItemOffhand() : entity.getHeldItemMainhand(), EnumHandSide.LEFT);
        }
        private void renderHeld(T entity, ItemStack stack, EnumHandSide side) {
            if (stack.isEmpty()) return;
            GlStateManager.pushMatrix();
            try (MaterialState ignored = new MaterialState()) {
                // Geo vertices use positive Y up; native ModelRenderer uses
                // scale(-1,-1,1) and its model origin 24 units above the feet.
                GlStateManager.translate(0F, 1.5F, 0F);
                GlStateManager.scale(-1F, -1F, 1F);
                if (entity.isChild()) {
                    GlStateManager.translate(0F, .75F, 0F); GlStateManager.scale(.5F, .5F, .5F);
                }
                if (entity.isSneaking()) GlStateManager.translate(0F, .2F, 0F);
                getSculkModel().postRenderSkeletonArm(.0625F, side);
                GlStateManager.rotate(-90F, 1F, 0F, 0F);
                GlStateManager.rotate(180F, 0F, 1F, 0F);
                boolean left = side == EnumHandSide.LEFT;
                GlStateManager.translate((left ? -1F : 1F) / 16F, .125F, -.625F);
                GlStateManager.color(1F, 1F, 1F, 1F);
                Minecraft.getMinecraft().getItemRenderer().renderItemSide(entity, stack,
                        left ? ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND
                                : ItemCameraTransforms.TransformType.THIRD_PERSON_RIGHT_HAND, left);
            } finally { GlStateManager.popMatrix(); }
        }
    }

    @Override public void doRender(T entity, double x, double y, double z, float yaw, float partial) {
        float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
        float displayX = lightX;
        if (entity.world.provider instanceof SculkWorldProvider) {
            displayX = Math.max(displayX, LegacyWorld.MINIMUM_ENTITY_BLOCK_LIGHT * 16F);
            Minecraft client = Minecraft.getMinecraft();
            if (client.player != null && client.player.isPotionActive(MobEffects.NIGHT_VISION)) {
                PotionEffect vision = client.player.getActivePotionEffect(MobEffects.NIGHT_VISION);
                float strength = vision == null || vision.getDuration() > 200 ? 1F
                        : .7F + MathHelper.sin((vision.getDuration() - partial) * (float) Math.PI * .2F) * .3F;
                displayX = Math.max(displayX, strength * 240F);
            }
        }
        try {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, displayX, lightY);
            super.doRender(entity, x, y, z, yaw, partial);
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
        }
    }

    @Override protected float getDeathMaxRotation(T entity) { return deathRotation; }

    @Override public void renderEarly(T entity, float partial, float red, float green, float blue, float alpha) {
        GlStateManager.scale(size, size, size);
        if (entity instanceof sculk.of.ixra.entity.SculkCreeperEntity) {
            float fuse = ((sculk.of.ixra.entity.SculkCreeperEntity) entity).getCreeperFlashIntensity(partial);
            float pulse = 1F + MathHelper.sin(fuse * 100F) * fuse * .01F;
            fuse = MathHelper.clamp(fuse, 0F, 1F); fuse *= fuse; fuse *= fuse;
            float horizontal = (1F + fuse * .4F) * pulse, vertical = (1F + fuse * .1F) / pulse;
            GlStateManager.scale(horizontal, vertical, horizontal);
        }
    }

    @Override public void render(GeoModel model, T entity, float partial, float red, float green, float blue, float alpha) {
        try (MaterialState state = new MaterialState()) {
            GlStateManager.disableCull();
            GlStateManager.enableRescaleNormal();
            renderEarly(entity, partial, red, green, blue, alpha);
            renderLate(entity, partial, red, green, blue, alpha);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            drawPose(model, slime ? "inner" : null, red, green, blue, alpha);
            renderBaseBrightness(model, entity);
            if (slime) {
                // Keep the core's depth, then blend the transparent shell last.
                GlStateManager.depthMask(false);
                drawPose(model, "outer", red, green, blue, alpha);
            }
            renderAfter(entity, partial, red, green, blue, alpha);
        }
    }

    private void drawPose(GeoModel model, String root, float red, float green, float blue, float alpha) {
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, ENTITY_FORMAT);
        for (GeoBone bone : model.topLevelBones)
            if (root == null || root.equals(bone.getName())) renderRecursively(buffer, bone, red, green, blue, alpha);
        tessellator.draw();
    }

    private void renderBaseBrightness(GeoModel model, T entity) {
        float strength = LegacyWorld.SHADER_ENTITY_EMISSIVE_STRENGTH;
        if (strength <= 0F || !bodyEmissionEnabled || entity.isInvisible() || renderOutlines || !ShaderEmissivePass.available()) return;
        // This is the successful base-material correction, without glow masks.
        // Never re-enter doRender/setLivingAnimations for this second draw.
        try (MaterialState state = new MaterialState(); ShaderEmissivePass ignored = ShaderEmissivePass.begin()) {
            bindEntityTexture(entity);
            GlStateManager.enableBlend();
            GlStateManager.disableAlpha();
            GlStateManager.disableLighting();
            GlStateManager.depthMask(false);
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            float tint = entity.hurtTime > 0 ? strength * .35F : strength;
            GlStateManager.color(strength, tint, tint, 1F);
            drawPose(model, slime ? "inner" : null, strength, tint, tint, 1F);
        }
    }

    /** Same GeckoLib cube transform, adding per-vertex lightmap coordinates. */
    @Override public void renderCube(BufferBuilder buffer, GeoCube cube, float red, float green, float blue, float alpha) {
        MATRIX_STACK.moveToPivot(cube);
        MATRIX_STACK.rotate(cube);
        MATRIX_STACK.moveBackFromPivot(cube);
        int block = Math.round(OpenGlHelper.lastBrightnessX), sky = Math.round(OpenGlHelper.lastBrightnessY);
        for (GeoQuad quad : cube.quads) {
            if (quad == null) continue;
            Vector3f normal = new Vector3f(quad.normal.getX(), quad.normal.getY(), quad.normal.getZ());
            MATRIX_STACK.getNormalMatrix().transform(normal);
            // GeckoLib's planar cubes need an outward normal on both sides.
            if ((cube.size.y == 0F || cube.size.z == 0F) && normal.x < 0F) normal.x = -normal.x;
            if ((cube.size.x == 0F || cube.size.z == 0F) && normal.y < 0F) normal.y = -normal.y;
            for (GeoVertex vertex : quad.vertices) {
                Vector4f position = new Vector4f(vertex.position.x, vertex.position.y, vertex.position.z, 1F);
                MATRIX_STACK.getModelMatrix().transform(position);
                buffer.pos(position.x, position.y, position.z).color(red, green, blue, alpha)
                        .tex(vertex.textureU, vertex.textureV).lightmap(sky, block)
                        .normal(normal.x, normal.y, normal.z).endVertex();
            }
        }
    }

    /** Scope all material state; both shader and shell draws reuse it. */
    private final class MaterialState implements AutoCloseable {
        private final float red, green, blue, opacity;
        private final float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
        private final boolean alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST), lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        private final boolean rescale = GL11.glIsEnabled(GL12_RESCALE_NORMAL), depth = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        private final int sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), destinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        private final int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), destinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        private static final int GL12_RESCALE_NORMAL = 0x803A;
        MaterialState() {
            materialColor.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, materialColor);
            red = materialColor.get(0); green = materialColor.get(1); blue = materialColor.get(2); opacity = materialColor.get(3);
        }
        @Override public void close() {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GlStateManager.color(red, green, blue, opacity);
            GlStateManager.depthMask(depth);
            GlStateManager.tryBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
            if (alpha) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha();
            if (lighting) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
            if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
            if (cull) GlStateManager.enableCull(); else GlStateManager.disableCull();
            if (rescale) GlStateManager.enableRescaleNormal(); else GlStateManager.disableRescaleNormal();
        }
    }
}
