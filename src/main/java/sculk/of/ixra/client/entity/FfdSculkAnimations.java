package sculk.of.ixra.client.entity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.vecmath.Matrix4f;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import sculk.of.ixra.entity.SculkAnimated;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.BoneSnapshot;
import software.bernie.geckolib3.model.provider.data.EntityModelData;
import xy177.farmersfuturedelight.client.model.ModelSalmon;
import xy177.farmersfuturedelight.client.model.ModelWarden;
import xy177.farmersfuturedelight.client.render.ModelFox;
import xy177.farmersfuturedelight.common.entity.EntityFox;
import xy177.farmersfuturedelight.common.entity.EntityWarden;
import xy177.farmersfuturedelight.common.entity.EntityWarden.Action;

/**
 * Uses FFD's actual pose evaluators while retaining AS geometry and textures.
 * The unspawned reference entities only adapt model input types. They are never
 * ticked, added to a world, or used for gameplay.
 */
public final class FfdSculkAnimations {
    private static final float SCALE = .0625F;
    private WardenRig wardenRig;
    private final Map<EntityLiving, WardenState> wardens = new WeakHashMap<>();

    public static boolean handles(String geometry) { return "radioactivewarden".equals(geometry); }

    /** The packaged FFD 1.7.2 has no Creaking entity/model implementation. */
    public static boolean hasCreakingModel() { return false; }

    public void apply(EntityLiving entity, List<IBone> bones, AnimationEvent<?> event) {
        if (wardenRig == null) wardenRig = new WardenRig();
        WardenState state = wardens.get(entity);
        if (state == null || state.reference.world != entity.world) {
            state = new WardenState(entity.world);
            wardens.put(entity, state);
        }
        float partial = event == null ? 0F : event.getPartialTick();
        float swing = event == null ? entity.limbSwing : event.getLimbSwing();
        float amount = event == null ? entity.limbSwingAmount : event.getLimbSwingAmount();
        float yaw = 0F, pitch = 0F;
        if (event != null) {
            List<EntityModelData> look = event.getExtraDataOfType(EntityModelData.class);
            if (!look.isEmpty()) {
                // GeoEntityRenderer negates its model-data look angles; FFD's
                // native model consumes the ordinary ModelBase angles.
                yaw = -look.get(0).netHeadYaw; pitch = -look.get(0).headPitch;
            }
        }
        state.sync(entity, partial);
        wardenRig.pose(state.reference, swing, amount, entity.ticksExisted + partial, yaw, pitch);
        wardenRig.copyTo(bones);
    }

    /** FFD's salmon accepts an arbitrary entity, including SculkFishEntity. */
    public static ModelBase createSalmonModel() { return new ModelSalmon(); }

    /**
     * Applies actual FFD fox pose deltas to the AS fox's existing parts. Call
     * this instead of the old FoxModel's own angle equations, so its first
     * invocation still sees the AS bind pose.
     */
    public static void copyFoxPose(EntityLiving entity, ModelRenderer head, ModelRenderer body,
            ModelRenderer tail, ModelRenderer[] legs, float swing, float amount, float age,
            float yaw, float pitch, float partial) {
        FoxHolder.RIG.copy(entity, head, body, tail, legs, swing, amount, age, yaw, pitch, partial);
    }

    private static final class FoxHolder { static final FoxRig RIG = new FoxRig(); }

    private static final class WardenState {
        final EntityWarden reference;
        boolean previousSwing;
        int previousSwingTick;
        double meleeStart = Double.NEGATIVE_INFINITY;

        WardenState(World world) { reference = new EntityWarden(world); }

        @SuppressWarnings("unchecked")
        void sync(EntityLiving source, float partial) {
            double now = source.ticksExisted + partial;
            if (source.isSwingInProgress && (!previousSwing || source.swingProgressInt < previousSwingTick))
                meleeStart = source.ticksExisted - Math.max(0, source.swingProgressInt);
            previousSwing = source.isSwingInProgress;
            previousSwingTick = source.swingProgressInt;
            Action action = Action.IDLE;
            double elapsed = 0D;
            if (now - meleeStart < duration(Action.MELEE)) { action = Action.MELEE; elapsed = now - meleeStart; }
            if (source instanceof SculkAnimated) {
                SculkAnimated animated = (SculkAnimated) source;
                // SONIC's epoch starts at the server charge trigger. Its age
                // therefore reaches FFD's emission frame when the server's
                // EntityBehavior.SONIC_WINDUP_TICKS releases damage/particles.
                // A later native melee swing must not rewind this skill clock.
                Action requested = "sonic".equals(animated.getAnimation()) ? Action.SONIC
                        : "yer".equals(animated.getAnimation()) ? Action.MELEE
                        : "kalkan".equals(animated.getAnimation()) ? Action.ROARING : Action.IDLE;
                double age = Math.max(0D, source.world.getTotalWorldTime() - animated.getAnimationTick() + partial);
                if (requested != Action.IDLE && age < duration(requested)) { action = requested; elapsed = age; }
            }
            if (!source.isEntityAlive()) action = Action.IDLE;
            reference.ticksExisted = source.ticksExisted;
            reference.hurtTime = source.hurtTime;
            reference.deathTime = source.deathTime;
            reference.limbSwing = source.limbSwing;
            reference.limbSwingAmount = source.limbSwingAmount;
            reference.prevLimbSwingAmount = source.prevLimbSwingAmount;
            reference.getDataManager().set((DataParameter<Byte>) WardenRig.ACTION_KEY, (byte) action.ordinal());
            reference.getDataManager().set((DataParameter<Integer>) WardenRig.START_KEY,
                    (int) source.world.getTotalWorldTime() - (int) Math.floor(elapsed - partial));
            try {
                int tendril = MathHelper.clamp(source.hurtTime, 0, 10);
                WardenRig.TENDRIL.setInt(reference, tendril);
                WardenRig.PREVIOUS_TENDRIL.setInt(reference, tendril);
            } catch (ReflectiveOperationException error) { throw incompatible(error); }
        }
    }

    private static int duration(Action action) {
        try { return WardenRig.DURATION.getInt(action); }
        catch (IllegalAccessException error) { throw incompatible(error); }
    }

    private static final class WardenRig {
        static final Field DURATION = field(Action.class, "duration");
        static final Object ACTION_KEY = get(field(EntityWarden.class, "ACTION"), null);
        static final Object START_KEY = get(field(EntityWarden.class, "ACTION_START"), null);
        static final Field TENDRIL = field(EntityWarden.class, "tendrilAnimation");
        static final Field PREVIOUS_TENDRIL = field(EntityWarden.class, "previousTendrilAnimation");
        private static final Method POSE = method(ModelWarden.class, "pose", EntityWarden.class,
                float.class, float.class, float.class, float.class, float.class);
        private static final Map<String, String> NAMES = new LinkedHashMap<>();
        static {
            NAMES.put("body", "body"); NAMES.put("head", "head");
            NAMES.put("left_arm", "leftarm"); NAMES.put("right_arm", "rightarm");
            NAMES.put("left_leg", "leftleg"); NAMES.put("right_leg", "rightleg");
            NAMES.put("left_tendril", "left_tendril"); NAMES.put("right_tendril", "right_tendril");
            NAMES.put("left_ribcage", "left_ribcage"); NAMES.put("right_ribcage", "right_ribcage");
        }
        final ModelWarden model = new ModelWarden();
        final PartNode root;
        final Map<String, PartNode> parts = new HashMap<>();

        WardenRig() {
            Object collection = get(field(ModelWarden.class, "parts"), model);
            root = new PartNode(get(field(collection.getClass(), "root"), collection), null, parts);
            root.update(true);
        }

        void pose(EntityWarden entity, float swing, float amount, float age, float yaw, float pitch) {
            try { POSE.invoke(model, entity, swing, amount, age, yaw, pitch); }
            catch (ReflectiveOperationException error) { throw incompatible(error); }
            root.update(false);
        }

        void copyTo(List<IBone> bones) {
            Map<String, IBone> targets = new HashMap<>();
            for (IBone bone : bones) targets.put(bone.getName(), bone);
            IBone rightArm = targets.get("rightarm");
            PartNode sourceArm = parts.get("right_arm");
            float scale = rightArm == null ? 1.57F : Math.abs(rightArm.getPivotX() / sourceArm.bindWorld.m03);
            for (Map.Entry<String, String> entry : NAMES.entrySet()) {
                IBone bone = targets.get(entry.getValue()); if (bone == null) continue;
                PartNode part = parts.get(entry.getKey());
                boolean child = entry.getKey().endsWith("tendril") || entry.getKey().endsWith("ribcage");
                Matrix4f posed = child ? part.local : part.world;
                Matrix4f bind = child ? part.bindLocal : part.bindWorld;
                BoneSnapshot original = bone.getInitialSnapshot();
                // Native ModelBase coordinates become Gecko positive-Y model
                // coordinates through (-X,-Y,+Z). Rotations use the same basis.
                Matrix4f deltaRotation = rotationDelta(posed, bind);
                reflectNativeRotation(deltaRotation);
                Matrix4f ownBind = rotation(original.rotationValueX, original.rotationValueY, original.rotationValueZ);
                deltaRotation.mul(ownBind);
                float[] angles = euler(deltaRotation);
                bone.setRotationX(angles[0]); bone.setRotationY(angles[1]); bone.setRotationZ(angles[2]);
                // GeoBone's positionX is negated by IGeoRenderer, so use the
                // native delta here to obtain the reflected model-space X.
                bone.setPositionX(original.positionOffsetX + (posed.m03 - bind.m03) * scale);
                bone.setPositionY(original.positionOffsetY - (posed.m13 - bind.m13) * scale);
                bone.setPositionZ(original.positionOffsetZ + (posed.m23 - bind.m23) * scale);
                bone.setScaleX(original.scaleValueX * columnLength(posed, 0) / columnLength(bind, 0));
                bone.setScaleY(original.scaleValueY * columnLength(posed, 1) / columnLength(bind, 1));
                bone.setScaleZ(original.scaleValueZ * columnLength(posed, 2) / columnLength(bind, 2));
            }
        }
    }

    private static final class PartNode {
        final Object part;
        final PartNode parent;
        final float[] transform;
        final List<PartNode> children = new ArrayList<>();
        final Matrix4f local = new Matrix4f(), world = new Matrix4f();
        final Matrix4f bindLocal = new Matrix4f(), bindWorld = new Matrix4f();
        PartNode(Object part, PartNode parent, Map<String, PartNode> names) {
            this.part = part; this.parent = parent;
            transform = (float[]) get(field(part.getClass(), "transform"), part);
            names.put((String) get(field(part.getClass(), "name"), part), this);
            for (Object child : (Object[]) get(field(part.getClass(), "children"), part))
                children.add(new PartNode(child, this, names));
        }
        void update(boolean bind) {
            local.set(transform(transform));
            world.set(local);
            if (parent != null) { world.set(parent.world); world.mul(local); }
            if (bind) { bindLocal.set(local); bindWorld.set(world); }
            for (PartNode child : children) child.update(bind);
        }
    }

    private static final class FoxRig {
        final ModelFox model = new ModelFox();
        final ModelRenderer head = (ModelRenderer) get(field(ModelFox.class, "head"), model);
        final ModelRenderer body = (ModelRenderer) get(field(ModelFox.class, "body"), model);
        final ModelRenderer tail = (ModelRenderer) get(field(ModelFox.class, "tail"), model);
        final ModelRenderer[] legs = (ModelRenderer[]) get(field(ModelFox.class, "legs"), model);
        final ModelRenderer[] sources = {head, body, tail, legs[0], legs[1], legs[2], legs[3]};
        final Matrix4f[] sourceBind = foxWorld(sources);
        final Map<ModelRenderer, Matrix4f> targetBind = new IdentityHashMap<>();
        final Map<EntityLiving, EntityFox> references = new WeakHashMap<>();
        void copy(EntityLiving entity, ModelRenderer targetHead, ModelRenderer targetBody, ModelRenderer targetTail,
                ModelRenderer[] targetLegs, float swing, float amount, float age, float yaw, float pitch, float partial) {
            EntityFox reference = references.get(entity);
            if (reference == null || reference.world != entity.world) { reference = new EntityFox(entity.world); references.put(entity, reference); }
            reference.ticksExisted = entity.ticksExisted;
            reference.setCrouching(entity.isSneaking());
            reference.setSleeping(false); reference.setSitting(false); reference.setPouncing(false);
            ModelRenderer[] targets = {targetHead, targetBody, targetTail, targetLegs[0], targetLegs[1], targetLegs[2], targetLegs[3]};
            for (ModelRenderer target : targets) if (!targetBind.containsKey(target)) targetBind.put(target, modelTransform(target));
            model.setLivingAnimations(reference, swing, amount, partial);
            model.setRotationAngles(swing, amount, age, yaw, pitch, SCALE, reference);
            Matrix4f[] posed = foxWorld(sources);
            for (int index = 0; index < targets.length; index++) {
                ModelRenderer target = targets[index]; Matrix4f own = targetBind.get(target);
                Matrix4f result = rotationDelta(posed[index], sourceBind[index]);
                Matrix4f ownRotation = rotationOnly(own); result.mul(ownRotation);
                float[] angles = euler(result);
                target.rotateAngleX = angles[0]; target.rotateAngleY = angles[1]; target.rotateAngleZ = angles[2];
                target.rotationPointX = own.m03 + posed[index].m03 - sourceBind[index].m03;
                target.rotationPointY = own.m13 + posed[index].m13 - sourceBind[index].m13;
                target.rotationPointZ = own.m23 + posed[index].m23 - sourceBind[index].m23;
                target.showModel = sources[index].showModel;
            }
        }
    }

    private static Matrix4f[] foxWorld(ModelRenderer[] parts) {
        Matrix4f[] matrices = new Matrix4f[parts.length];
        for (int index = 0; index < parts.length; index++) matrices[index] = modelTransform(parts[index]);
        Matrix4f tail = new Matrix4f(matrices[1]); tail.mul(matrices[2]); matrices[2] = tail;
        return matrices;
    }

    private static Matrix4f modelTransform(ModelRenderer part) {
        return transform(new float[]{part.rotationPointX, part.rotationPointY, part.rotationPointZ,
                part.rotateAngleX, part.rotateAngleY, part.rotateAngleZ, 1, 1, 1});
    }

    private static Matrix4f transform(float[] values) {
        Matrix4f matrix = rotation(values[3], values[4], values[5]);
        matrix.m03 = values[0]; matrix.m13 = values[1]; matrix.m23 = values[2];
        matrix.m00 *= values[6]; matrix.m10 *= values[6]; matrix.m20 *= values[6];
        matrix.m01 *= values[7]; matrix.m11 *= values[7]; matrix.m21 *= values[7];
        matrix.m02 *= values[8]; matrix.m12 *= values[8]; matrix.m22 *= values[8];
        return matrix;
    }

    private static Matrix4f rotation(float x, float y, float z) {
        Matrix4f matrix = new Matrix4f(); matrix.rotZ(z);
        Matrix4f next = new Matrix4f(); next.rotY(y); matrix.mul(next); next.rotX(x); matrix.mul(next);
        return matrix;
    }

    private static Matrix4f rotationOnly(Matrix4f source) {
        Matrix4f matrix = new Matrix4f(source);
        float x = columnLength(matrix, 0), y = columnLength(matrix, 1), z = columnLength(matrix, 2);
        matrix.m00 /= x; matrix.m10 /= x; matrix.m20 /= x;
        matrix.m01 /= y; matrix.m11 /= y; matrix.m21 /= y;
        matrix.m02 /= z; matrix.m12 /= z; matrix.m22 /= z;
        matrix.m03 = matrix.m13 = matrix.m23 = 0F;
        return matrix;
    }

    private static Matrix4f rotationDelta(Matrix4f pose, Matrix4f bind) {
        Matrix4f inverse = rotationOnly(bind); inverse.transpose();
        Matrix4f matrix = rotationOnly(pose); matrix.mul(inverse); return matrix;
    }

    private static float columnLength(Matrix4f matrix, int column) {
        float x = matrix.getElement(0, column), y = matrix.getElement(1, column), z = matrix.getElement(2, column);
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static void reflectNativeRotation(Matrix4f matrix) {
        matrix.m02 = -matrix.m02; matrix.m12 = -matrix.m12;
        matrix.m20 = -matrix.m20; matrix.m21 = -matrix.m21;
    }

    private static float[] euler(Matrix4f matrix) {
        float y = (float) Math.asin(MathHelper.clamp(-matrix.m20, -1F, 1F));
        float x, z;
        if (Math.abs(Math.cos(y)) > .000001D) {
            x = (float) Math.atan2(matrix.m21, matrix.m22); z = (float) Math.atan2(matrix.m10, matrix.m00);
        } else {
            x = (float) Math.atan2(-matrix.m12, matrix.m11); z = 0F;
        }
        return new float[]{x, y, z};
    }

    private static Field field(Class<?> owner, String name) {
        try { Field field = owner.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException error) { throw incompatible(error); }
    }
    private static Method method(Class<?> owner, String name, Class<?>... arguments) {
        try { Method method = owner.getDeclaredMethod(name, arguments); method.setAccessible(true); return method; }
        catch (ReflectiveOperationException error) { throw incompatible(error); }
    }
    private static Object get(Field field, Object target) {
        try { return field.get(target); }
        catch (IllegalAccessException error) { throw incompatible(error); }
    }
    private static IllegalStateException incompatible(Exception error) {
        return new IllegalStateException("FFD native animation API differs from the supported FFD 1.7.2 model API", error);
    }
}
