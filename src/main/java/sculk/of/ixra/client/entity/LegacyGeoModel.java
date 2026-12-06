package sculk.of.ixra.client.entity;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.BufferUtils;

/** Chest-only Bedrock tile renderer. Living entities use GeckoLib 3. */
public final class LegacyGeoModel extends ModelBase {
    // Shader renderers need explicit secondary UVs and color in the vertex
    // stream. POSITION_TEX_NORMAL relies on fixed-function current attributes,
    // which are not reliable inputs to an external entity shader/VAO.
    private static final VertexFormat ENTITY_FORMAT = new VertexFormat()
            .addElement(DefaultVertexFormats.POSITION_3F).addElement(DefaultVertexFormats.COLOR_4UB)
            .addElement(DefaultVertexFormats.TEX_2F).addElement(DefaultVertexFormats.TEX_2S)
            .addElement(DefaultVertexFormats.NORMAL_3B).addElement(DefaultVertexFormats.PADDING_1B);
    private final Map<String, Bone> bones = new LinkedHashMap<>();
    private final List<Bone> roots = new ArrayList<>();
    private final Map<String, Animation> animations = new HashMap<>();
    private final double[] bindPose, tilePose, sample = new double[3];
    // LWJGL 2's glGetFloat wrapper requires a 16-float destination even for
    // the four-component GL_CURRENT_COLOR query.
    private final FloatBuffer colorBuffer = BufferUtils.createFloatBuffer(16);
    private float colorR, colorG, colorB, colorA;
    private int lightU, lightV;

    public LegacyGeoModel(String file) {
        JsonObject geometry = read("legacy/geo/" + file + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject description = geometry.getAsJsonObject("description");
        textureWidth = description.get("texture_width").getAsInt();
        textureHeight = description.get("texture_height").getAsInt();
        for (JsonElement element : geometry.getAsJsonArray("bones")) {
            Bone bone = new Bone(element.getAsJsonObject(), bones.size() * 9);
            bones.put(bone.name, bone);
        }
        bindPose = new double[bones.size() * 9];
        tilePose = new double[bindPose.length];
        for (Bone bone : bones.values()) {
            Bone parent = bones.get(bone.parent);
            if (parent == null) roots.add(bone);
            else { parent.children.add(bone); bone.parentPivot = parent.pivot; }
            System.arraycopy(bone.baseRotation, 0, bindPose, bone.offset, 3);
            Arrays.fill(bindPose, bone.offset + 6, bone.offset + 9, 1D);
        }
        for (Map.Entry<String, JsonElement> entry : read("animations/" + file + ".animation.json").getAsJsonObject("animations").entrySet())
            animations.put(entry.getKey(), new Animation(entry.getValue().getAsJsonObject()));

    }

    private static JsonObject read(String path) {
        try (InputStreamReader reader = new InputStreamReader(Minecraft.getMinecraft().getResourceManager()
                .getResource(new ResourceLocation("sculks_of_arda", path)).getInputStream(), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader).getAsJsonObject();
        } catch (Exception error) { throw new IllegalStateException("Cannot read upstream model " + path, error); }
    }

    /** Positive-Y model coordinates, shared by the chest tile and its item. */
    public void renderAnimation(String name, double seconds, float scale) {
        System.arraycopy(bindPose, 0, tilePose, 0, bindPose.length);
        Animation animation = animations.get(name);
        if (animation != null) animation.apply(seconds, animation.loop, tilePose);
        captureVertexAttributes();
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.scale(scale, scale, scale);
            GlStateManager.disableCull();
            for (Bone root : roots) root.render(tilePose);
        } finally {
            if (culling) GlStateManager.enableCull(); else GlStateManager.disableCull();
            restoreVertexColor();
            GlStateManager.popMatrix();
        }
    }

    private void captureVertexAttributes() {
        colorBuffer.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, colorBuffer);
        colorR = colorBuffer.get(0); colorG = colorBuffer.get(1);
        colorB = colorBuffer.get(2); colorA = colorBuffer.get(3);
        // Snapshot the current material pass, rather than querying the entity:
        // glow passes deliberately use (240,240), while the base uses world
        // lighting and inventory/chest callers supply their own lightmap.
        lightU = Math.round(OpenGlHelper.lastBrightnessX);
        lightV = Math.round(OpenGlHelper.lastBrightnessY);
    }

    private void restoreVertexColor() {
        // Vanilla's uploader invalidates its color cache after a color array.
        // Reestablish the caller's tint/alpha for subsequent models and layers.
        GlStateManager.color(colorR, colorG, colorB, colorA);
    }

    private final class Animation {
        final Track[] tracks;
        final double length;
        final boolean loop;
        Animation(JsonObject data) {
            List<Track> compiled = new ArrayList<>(); double inferredLength = 0D;
            if (data.has("bones")) for (Map.Entry<String, JsonElement> entry : data.getAsJsonObject("bones").entrySet()) {
                Track track = new Track(bones.get(entry.getKey()), entry.getValue().getAsJsonObject());
                inferredLength = Math.max(inferredLength, track.length());
                if (track.bone != null) compiled.add(track);
            }
            tracks = compiled.toArray(new Track[0]);
            length = data.has("animation_length") ? data.get("animation_length").getAsDouble() : inferredLength == 0D ? Double.MAX_VALUE : inferredLength;
            loop = data.has("loop") && data.get("loop").isJsonPrimitive() && "true".equals(data.get("loop").getAsString());
        }
        void apply(double seconds, boolean repeat, double[] pose) {
            double time = Math.max(0D, seconds);
            if (length > 0D) time = repeat ? time % length : Math.min(time, length);
            for (Track track : tracks) track.apply(time, pose);
        }
    }

    private final class Track {
        final Bone bone;
        final LegacyGeoAnimation.Channel rotation, position, scaling;
        Track(Bone bone, JsonObject data) {
            this.bone = bone;
            rotation = new LegacyGeoAnimation.Channel(data.get("rotation"), 0D);
            position = new LegacyGeoAnimation.Channel(data.get("position"), 0D);
            scaling = new LegacyGeoAnimation.Channel(data.get("scale"), 1D);
        }
        double length() { return Math.max(rotation.length, Math.max(position.length, scaling.length)); }
        void apply(double time, double[] pose) {
            int at = bone.offset;
            if (rotation.present) {
                rotation.sample(time, sample);
                pose[at] = bone.baseRotation[0] - sample[0]; pose[at + 1] = bone.baseRotation[1] - sample[1]; pose[at + 2] = bone.baseRotation[2] + sample[2];
            }
            if (position.present) {
                position.sample(time, sample);
                pose[at + 3] = -sample[0]; pose[at + 4] = sample[1]; pose[at + 5] = sample[2];
            }
            if (scaling.present) { scaling.sample(time, sample); System.arraycopy(sample, 0, pose, at + 6, 3); }
        }
    }

    private final class Bone {
        final String name, parent;
        final int offset;
        final double[] pivot, baseRotation;
        final LegacyGeoGeometry.Vertex[] vertices;
        final List<Bone> children = new ArrayList<>();
        final boolean hidden;
        double[] parentPivot = new double[3];
        Bone(JsonObject data, int offset) {
            this.offset = offset;
            name = data.get("name").getAsString(); parent = data.has("parent") ? data.get("parent").getAsString() : "";
            pivot = LegacyGeoGeometry.vector(data.get("pivot")); pivot[0] *= -1D;
            baseRotation = LegacyGeoGeometry.vector(data.get("rotation")); baseRotation[0] *= -1D; baseRotation[1] *= -1D;
            hidden = data.has("neverRender") && data.get("neverRender").getAsBoolean();
            double inflate = data.has("inflate") ? data.get("inflate").getAsDouble() : 0D;
            List<LegacyGeoGeometry.Vertex> baked = new ArrayList<>();
            if (data.has("cubes")) for (JsonElement cube : data.getAsJsonArray("cubes"))
                Collections.addAll(baked, LegacyGeoGeometry.bakeCube(cube.getAsJsonObject(), inflate, textureWidth, textureHeight));
            vertices = baked.toArray(new LegacyGeoGeometry.Vertex[0]);
        }
        void render(double[] pose) {
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(pivot[0] - parentPivot[0] + pose[offset + 3], pivot[1] - parentPivot[1] + pose[offset + 4], pivot[2] - parentPivot[2] + pose[offset + 5]);
                GlStateManager.rotate((float) pose[offset + 2], 0, 0, 1); GlStateManager.rotate((float) pose[offset + 1], 0, 1, 0); GlStateManager.rotate((float) pose[offset], 1, 0, 0);
                GlStateManager.scale(pose[offset + 6], pose[offset + 7], pose[offset + 8]);
                if (!hidden && vertices.length > 0) {
                    Tessellator tessellator = Tessellator.getInstance(); BufferBuilder buffer = tessellator.getBuffer();
                    buffer.begin(GL11.GL_QUADS, ENTITY_FORMAT);
                    for (LegacyGeoGeometry.Vertex vertex : vertices)
                        buffer.pos(vertex.x - pivot[0], vertex.y - pivot[1], vertex.z - pivot[2])
                                .color(colorR, colorG, colorB, colorA).tex(vertex.u, vertex.v)
                                // 1.12 stores the second short first. Match
                                // native particles: arguments are sky, block;
                                // the GPU receives block (U), sky (V).
                                .lightmap(lightV, lightU).normal(vertex.nx, vertex.ny, vertex.nz).endVertex();
                    tessellator.draw();
                }
                for (Bone child : children) child.render(pose);
            } finally { GlStateManager.popMatrix(); }
        }
    }

    // Small entry points retained for the existing asset-verification tool.
    private static double[] channel(JsonElement data, double time, double fallback) {
        double[] output = new double[3]; new LegacyGeoAnimation.Channel(data, fallback).sample(time, output); return output;
    }
    private static double number(JsonElement value, double time) { return LegacyGeoAnimation.expression(value).at(time); }
}
