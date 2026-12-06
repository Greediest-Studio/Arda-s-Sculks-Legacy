package sculk.of.ixra.client.entity;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import sculk.of.ixra.entity.SculkAnimated;

/** Baked Bedrock geometry and animation channels matching the source's GeckoLib 4.7 convention. */
public final class LegacyGeoModel extends ModelBase {
    private final Map<String, Bone> bones = new LinkedHashMap<>();
    private final List<Bone> roots = new ArrayList<>();
    private final Map<String, Animation> animations = new HashMap<>();
    private final Map<Entity, Playback> playbacks = new WeakHashMap<>();
    private final String file;
    private final double[] bindPose, tilePose, sample = new double[3];
    private final int headOffset;
    private final double transitionTicks;
    private String rootFilter;

    /** Select a material's root subtree; the renderer restores null after its passes. */
    public void setRootFilter(String rootName) { rootFilter = rootName; }

    public LegacyGeoModel(String file) {
        this.file = file;
        JsonObject geometry = read("geo/" + file + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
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
        // These six source models overwrite head X/Y after animation sampling.
        String headName = file.equals("sculkcreeperanimation") || file.equals("sculkskeleton") || file.equals("sculkenderman") ? "Head"
                : file.equals("sculkcreaking") || file.equals("radioactivewarden") || file.equals("shadowhunter") ? "head" : "";
        Bone head = bones.get(headName);
        headOffset = head == null ? -1 : head.offset;
        transitionTicks = file.equals("shadowhunter") ? 1D
                : file.equals("sculkenderman") || file.equals("sculkgolembossreloaded") || file.equals("radioactivewarden") ? 3D : 4D;
    }

    private static JsonObject read(String path) {
        try (InputStreamReader reader = new InputStreamReader(Minecraft.getMinecraft().getResourceManager()
                .getResource(new ResourceLocation("sculks_of_arda", path)).getInputStream(), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader).getAsJsonObject();
        } catch (Exception error) { throw new IllegalStateException("Cannot read upstream model " + path, error); }
    }

    @Override public void render(Entity entity, float swing, float amount, float age, float yaw, float pitch, float scale) {
        if (!(entity instanceof EntityLivingBase)) return;
        Playback playback = playbacks.get(entity);
        if (playback == null) { playback = new Playback(); playbacks.put(entity, playback); }
        playback.update((EntityLivingBase) entity, amount, age);
        if (headOffset >= 0) { playback.pose[headOffset] = pitch; playback.pose[headOffset + 1] = yaw; }
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.pushMatrix();
        try {
            // Cancel RenderLivingBase's Y-down transform. Geometry already uses
            // Gecko's reflected-X, positive-Y coordinate convention.
            GlStateManager.translate(0D, 24D * scale, 0D);
            GlStateManager.scale(-scale, -scale, scale);
            GlStateManager.disableCull();
            for (Bone root : roots) if (rootFilter == null || root.name.equals(rootFilter)) root.render(playback.pose);
        } finally {
            if (culling) GlStateManager.enableCull(); else GlStateManager.disableCull();
            GlStateManager.popMatrix();
        }
    }

    /** Positive-Y model coordinates, shared by the chest tile and its item. */
    public void renderAnimation(String name, double seconds, float scale) {
        System.arraycopy(bindPose, 0, tilePose, 0, bindPose.length);
        Animation animation = animations.get(name);
        if (animation != null) animation.apply(seconds, animation.loop, tilePose);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.scale(scale, scale, scale);
            GlStateManager.disableCull();
            for (Bone root : roots) root.render(tilePose);
        } finally {
            if (culling) GlStateManager.enableCull(); else GlStateManager.disableCull();
            GlStateManager.popMatrix();
        }
    }

    private String movement(EntityLivingBase entity, float amount) {
        String prefix = file.equals("shadowhunter") ? "animation.ShadowHunter." : "";
        if (entity.deathTime > 0) {
            if (animations.containsKey(prefix + "death")) return prefix + "death";
            if (animations.containsKey("olme")) return "olme";
        }
        if (Math.abs(amount) > .15F) {
            if (entity.isSprinting() && animations.containsKey(prefix + "run")) return prefix + "run";
            return prefix + (animations.containsKey(prefix + "walk") ? "walk" : "yurume");
        }
        return prefix + (animations.containsKey(prefix + "ambient") ? "ambient" : "yasam");
    }

    private String attack() {
        return file.equals("sculkskeleton") ? "yay" : file.equals("sculkgolembossreloaded") ? "sald\u0131r\u0131normal"
                : file.equals("shadowhunter") ? "animation.ShadowHunter.attack" : "attack";
    }

    /** Entity-local controller clocks also keep base/glow passes on the same pose. */
    private final class Playback {
        final double[] pose = bindPose.clone(), target = bindPose.clone(), from = bindPose.clone();
        String movement = "", procedure = "";
        Animation attackAnimation;
        int procedureTick;
        double movementStart, attackStart, transitionStart, previousTime = Double.NaN;
        float previousSwing;
        int previousSwingTick;
        boolean initialized, dead;

        void update(EntityLivingBase entity, float amount, double now) {
            double partial = now - entity.ticksExisted;
            String nextMovement = movement(entity, amount);
            String nextProcedure = "";
            int nextProcedureTick = 0;
            double procedureSeconds = 0D;
            Animation procedureAnimation = null;
            if (entity instanceof SculkAnimated && entity.deathTime <= 0) {
                SculkAnimated animated = (SculkAnimated) entity;
                nextProcedure = animated.getAnimation();
                nextProcedureTick = animated.getAnimationTick();
                procedureSeconds = Math.max(0D, (entity.world.getTotalWorldTime() - nextProcedureTick + partial) / 20D);
                procedureAnimation = animations.get(nextProcedure);
                if (procedureAnimation == null || (!procedureAnimation.loop && procedureSeconds > procedureAnimation.length)) {
                    nextProcedure = ""; procedureAnimation = null;
                }
            }
            boolean nextDead = entity.deathTime > 0;
            boolean changed = false;
            if (!initialized || now < previousTime) {
                initialized = false; movement = nextMovement; movementStart = now; attackAnimation = null;
                System.arraycopy(bindPose, 0, pose, 0, pose.length);
            }
            if (!movement.equals(nextMovement) || dead != nextDead) {
                movement = nextMovement; movementStart = now; changed = true;
            }
            if (attackAnimation != null && (nextDead || (now - attackStart) / 20D > attackAnimation.length)) {
                attackAnimation = null; changed = true;
            }
            // Attack clips outlive vanilla's six-tick arm swing and do not
            // restart when a renderer performs another texture pass.
            boolean swingStarted = entity.swingProgress > 0F && (previousSwing <= 0F || entity.swingProgressInt < previousSwingTick);
            if (!nextDead && attackAnimation == null && swingStarted) {
                attackAnimation = animations.get(attack());
                if (attackAnimation != null) { attackStart = now - Math.max(0D, entity.swingProgressInt + partial); changed = true; }
            }
            if (!procedure.equals(nextProcedure) || procedureTick != nextProcedureTick) changed = true;
            if (changed || !initialized) {
                System.arraycopy(pose, 0, from, 0, pose.length);
                transitionStart = now;
                if (procedureAnimation != null) transitionStart -= Math.min(transitionTicks, procedureSeconds * 20D);
                if (!initialized && procedureAnimation == null) transitionStart -= transitionTicks;
            }
            procedure = nextProcedure; procedureTick = nextProcedureTick; dead = nextDead;
            System.arraycopy(bindPose, 0, target, 0, target.length);
            Animation movementAnimation = animations.get(movement);
            if (movementAnimation != null && procedureAnimation == null) {
                double time = nextDead ? (entity.deathTime + partial) / 20D : (now - movementStart) / 20D;
                movementAnimation.apply(time, !nextDead, target);
            }
            if (attackAnimation != null) attackAnimation.apply((now - attackStart) / 20D, false, target);
            if (procedureAnimation != null) procedureAnimation.apply(procedureSeconds, procedureAnimation.loop, target);
            double alpha = Math.max(0D, Math.min(1D, (now - transitionStart) / transitionTicks));
            for (int i = 0; i < pose.length; i++) pose[i] = from[i] + (target[i] - from[i]) * alpha;
            previousTime = now; previousSwing = entity.swingProgress; previousSwingTick = entity.swingProgressInt; initialized = true;
        }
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
                    buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_NORMAL);
                    for (LegacyGeoGeometry.Vertex vertex : vertices)
                        buffer.pos(vertex.x - pivot[0], vertex.y - pivot[1], vertex.z - pivot[2]).tex(vertex.u, vertex.v).normal(vertex.nx, vertex.ny, vertex.nz).endVertex();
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
