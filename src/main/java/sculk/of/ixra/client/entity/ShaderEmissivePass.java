package sculk.of.ixra.client.entity;

import java.lang.reflect.Method;
import java.util.Optional;
import org.apache.logging.log4j.LogManager;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/** Optional Iris/Actinium eyes shader scope, matching the native eyes-layer hooks. */
final class ShaderEmissivePass implements AutoCloseable {
    private static final ShaderEmissivePass NONE = new ShaderEmissivePass(false, false, 0F, 0F);
    private static Api api;
    private static boolean discovered, failed;
    private final boolean active;
    private final boolean polygonOffset;
    private final float polygonFactor, polygonUnits;

    private ShaderEmissivePass(boolean active, boolean polygonOffset, float polygonFactor, float polygonUnits) {
        this.active = active; this.polygonOffset = polygonOffset;
        this.polygonFactor = polygonFactor; this.polygonUnits = polygonUnits;
    }

    static boolean available() {
        if (!discovered) {
            discovered = true;
            try { api = new Api(); }
            catch (ClassNotFoundException ignored) { }
            catch (ReflectiveOperationException | LinkageError failure) { disable(failure); }
        }
        if (api == null || failed) return false;
        try { return ((Optional<?>) api.pack.invoke(null)).isPresent() && !(Boolean) api.fallback.invoke(null); }
        catch (ReflectiveOperationException | LinkageError failure) { disable(failure); return false; }
    }

    static ShaderEmissivePass begin() {
        if (!available()) return NONE;
        boolean offset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        float factor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR), units = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);
        try {
            api.begin.invoke(null, api.eyes);
            GlStateManager.enablePolygonOffset(); GlStateManager.doPolygonOffset(-1F, -1F);
            return new ShaderEmissivePass(true, offset, factor, units);
        }
        catch (ReflectiveOperationException | LinkageError failure) { disable(failure); return NONE; }
    }

    @Override public void close() {
        if (!active) return;
        try { api.end.invoke(null); }
        catch (ReflectiveOperationException | LinkageError failure) { disable(failure); }
        finally {
            GlStateManager.doPolygonOffset(polygonFactor, polygonUnits);
            if (polygonOffset) GlStateManager.enablePolygonOffset(); else GlStateManager.disablePolygonOffset();
        }
    }

    private static void disable(Throwable failure) {
        if (!failed) LogManager.getLogger("Arda Entity Shaders").warn("Iris emissive entity adapter is unavailable", failure);
        failed = true;
    }

    private static final class Api {
        final Method pack, fallback, begin, end;
        final Object eyes;
        Api() throws ReflectiveOperationException {
            ClassLoader loader = ShaderEmissivePass.class.getClassLoader();
            Class<?> iris = Class.forName("net.coderbot.iris.Iris", false, loader);
            Class<?> programs = Class.forName("net.coderbot.iris.layer.GbufferPrograms", false, loader);
            Class<?> condition = Class.forName("net.coderbot.iris.gbuffer_overrides.matching.SpecialCondition", false, loader);
            pack = iris.getMethod("getCurrentPack"); fallback = iris.getMethod("isFallback");
            begin = programs.getMethod("setupSpecialRenderCondition", condition);
            end = programs.getMethod("teardownSpecialRenderCondition"); eyes = condition.getField("ENTITY_EYES").get(null);
        }
    }
}
