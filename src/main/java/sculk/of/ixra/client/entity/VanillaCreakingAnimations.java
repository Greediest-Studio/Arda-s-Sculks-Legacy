package sculk.of.ixra.client.entity;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.math.MathHelper;
import sculk.of.ixra.entity.SculkCreakingEntity;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.BoneSnapshot;
import software.bernie.geckolib3.model.provider.data.EntityModelData;

/**
 * Port of Minecraft 1.21.4 CreakingModel/CreakingAnimation. The source model's
 * complete linear keyframe tables are retargeted to AS's corresponding bones.
 * The movement phase and weight come from native limb swing, including the
 * vanilla hurt packet's limb kick; no AS procedure or Gecko clip is played.
 */
public final class VanillaCreakingAnimations {
    private static final int ROTATION = 0, POSITION = 1, SCALE = 2;
    private static final float DEG = .017453292F;
    private final Map<EntityLiving, Occurrences> occurrences = new WeakHashMap<>();

    public static boolean handles(String file) { return "sculkcreaking".equals(file); }
    public static boolean supports(EntityLiving entity) { return entity instanceof SculkCreakingEntity; }

    public boolean apply(EntityLiving entity, List<IBone> bones, AnimationEvent<?> event) {
        return apply(entity, bones, event, event == null ? 0F : event.getPartialTick());
    }

    public boolean apply(EntityLiving entity, List<IBone> bones, AnimationEvent<?> event, float partial) {
        if (!supports(entity)) return false;
        reset(bones);
        float yaw = MathHelper.wrapDegrees(entity.rotationYawHead - entity.renderYawOffset), pitch = entity.rotationPitch;
        if (event != null) {
            List<EntityModelData> look = event.getExtraDataOfType(EntityModelData.class);
            if (!look.isEmpty()) { yaw = -look.get(0).netHeadYaw; pitch = -look.get(0).headPitch; }
        }
        IBone head = bone(bones, "head");
        if (head != null) {
            head.setRotationX(head.getRotationX() - pitch * DEG);
            head.setRotationY(head.getRotationY() - yaw * DEG);
        }
        float limb = event == null ? entity.limbSwing - entity.limbSwingAmount * (1F - partial) : event.getLimbSwing();
        float weight = event == null ? entity.prevLimbSwingAmount + (entity.limbSwingAmount - entity.prevLimbSwingAmount) * partial : event.getLimbSwingAmount();
        // Model.animateWalk(definition, limbSwing, amount, 1, 1): the cast to
        // milliseconds is part of the original source animation's timing.
        if (entity.isEntityAlive()) WALK.apply(bones, (long) (limb * 50F) / 1000F, Math.min(weight, 1F));
        Occurrences state = occurrences.get(entity);
        if (state == null) { state = new Occurrences(); occurrences.put(entity, state); }
        state.observe(entity);
        float now = entity.ticksExisted + partial;
        float attackTime = now - state.attackStart;
        if (attackTime >= 0F && attackTime < 15F) ATTACK.apply(bones, (long) (attackTime * 50F) / 1000F, 1F);
        float hurtTime = now - state.hurtStart;
        if (hurtTime >= 0F && hurtTime < 8F) INVULNERABLE.apply(bones, (long) (hurtTime * 50F) / 1000F, 1F);
        if (entity.deathTime > 0) DEATH.apply(bones, (long) ((entity.deathTime - 1 + partial) * 50F) / 1000F, 1F);
        return true;
    }

    /** Native attack and invulnerability states last 15 and 8 entity ticks. */
    private static final class Occurrences {
        int previousSwingTick, previousHurt;
        boolean previousSwing;
        float attackStart = Float.NEGATIVE_INFINITY, hurtStart = Float.NEGATIVE_INFINITY;
        void observe(EntityLiving entity) {
            if (entity.isSwingInProgress && (!previousSwing || entity.swingProgressInt < previousSwingTick))
                attackStart = entity.ticksExisted - Math.max(0, entity.swingProgressInt);
            if (entity.hurtTime > previousHurt)
                hurtStart = entity.ticksExisted - Math.max(0, entity.maxHurtTime - entity.hurtTime);
            previousSwing = entity.isSwingInProgress;
            previousSwingTick = entity.swingProgressInt;
            previousHurt = entity.hurtTime;
        }
    }

    private static IBone bone(List<IBone> bones, String name) {
        for (IBone bone : bones) if (name.equals(bone.getName())) return bone;
        return null;
    }

    private static void reset(List<IBone> bones) {
        for (IBone bone : bones) {
            BoneSnapshot initial = bone.getInitialSnapshot();
            bone.setRotationX(initial.rotationValueX); bone.setRotationY(initial.rotationValueY); bone.setRotationZ(initial.rotationValueZ);
            bone.setPositionX(initial.positionOffsetX); bone.setPositionY(initial.positionOffsetY); bone.setPositionZ(initial.positionOffsetZ);
            bone.setScaleX(initial.scaleValueX); bone.setScaleY(initial.scaleValueY); bone.setScaleZ(initial.scaleValueZ);
        }
    }

    /** The 1.21.4 source uses LINEAR for every one of these 192 keyframes. */
    private static final class Clip {
        final float length; final boolean looping; final Track[] tracks;
        Clip(float length, boolean looping, Track... tracks) { this.length = length; this.looping = looping; this.tracks = tracks; }
        void apply(List<IBone> bones, float time, float weight) {
            if (weight == 0F) return;
            if (looping) time %= length;
            for (Track track : tracks) track.apply(bones, time, weight);
        }
    }

    /** Direct port of KeyframeAnimations' segment selection and LINEAR lerp. */
    private static final class Track {
        final String name; final int target; final float[] frames;
        Track(String name, int target, float... frames) { this.name = name; this.target = target; this.frames = frames; }
        void apply(List<IBone> bones, float time, float weight) {
            IBone bone = bone(bones, name);
            if (bone == null) return;
            int left = 0, last = frames.length - 4;
            while (left < last && time >= frames[left + 4]) left += 4;
            int right = Math.min(left + 4, last);
            float span = frames[right] - frames[left];
            float fraction = right == left ? 0F : MathHelper.clamp((time - frames[left]) / span, 0F, 1F);
            float x = (frames[left + 1] + fraction * (frames[right + 1] - frames[left + 1])) * weight;
            float y = (frames[left + 2] + fraction * (frames[right + 2] - frames[left + 2])) * weight;
            float z = (frames[left + 3] + fraction * (frames[right + 3] - frames[left + 3])) * weight;
            if (target == ROTATION) {
                bone.setRotationX(bone.getRotationX() - x * DEG);
                bone.setRotationY(bone.getRotationY() - y * DEG);
                bone.setRotationZ(bone.getRotationZ() + z * DEG);
            } else if (target == POSITION) {
                // Native posVec flips Y; the Y-up AS coordinate conversion
                // flips it back. Gecko's positionX is reflected by its matrix.
                bone.setPositionX(bone.getPositionX() + x);
                bone.setPositionY(bone.getPositionY() + y);
                bone.setPositionZ(bone.getPositionZ() + z);
            } else {
                // scaleVec subtracts one BEFORE interpolation and weighting.
                bone.setScaleX(bone.getScaleX() + x - weight);
                bone.setScaleY(bone.getScaleY() + y - weight);
                bone.setScaleZ(bone.getScaleZ() + z - weight);
            }
        }
    }

    private static final Clip WALK = new Clip(1.125F, true,

            new Track("upper_body", ROTATION, 0F, 26.8802F, -23.399F, -9.0616F, 0.125F, -2.2093F, 5.9119F, 0.0675F, 0.5417F, 23.0778F, 14.2906F, 4.6066F, 0.7083F, -10F, 0F, 0F, 0.875F, 7.5F, 0F, 0F, 1.125F, 26.8802F, -23.399F, -9.0616F),
            new Track("head", ROTATION, 0F, 0F, 0F, 0F, 0.0417F, -17.5F, -62.5F, 0F, 0.0833F, 0F, 0F, 0F, 0.4167F, 0F, 0F, 0F, 0.4583F, 0F, 15F, 0F, 0.5F, 0F, 0F, 0F, 1.0417F, 0F, 0F, 0F, 1.0833F, -37.1532F, 81.1131F, -28.3621F, 1.125F, 0F, 0F, 0F),
            new Track("right_arm", ROTATION, 0F, 12.5F, 0F, 0F, 0.25F, -32F, 0F, 0F, 0.875F, 12F, 0F, 0F, 1.125F, -15F, 0F, 0F),
            new Track("left_arm", ROTATION, 0F, -15F, 0F, 0F, 0.125F, 10F, 0F, 0F, 0.5417F, -25F, 0F, 0F, 0.75F, -9.0923F, 0F, 0F, 0.7917F, -15.137F, -66.7758F, 13.9603F, 0.8333F, -9.0923F, 0F, 0F, 1F, 10F, 0F, 0F, 1.125F, -15F, 0F, 0F),
            new Track("left_leg", ROTATION, 0F, 0F, 0F, 0F, 0.25F, 30F, 0F, 0F, 0.375F, 49.8924F, -3.8282F, 3.2187F, 0.5F, 17.5F, 0F, 0F, 0.625F, -56.5613F, -12.2403F, -8.7374F, 0.9167F, 0F, 0F, 0F, 1.125F, 0F, 0F, 0F),
            new Track("left_leg", POSITION, 0F, 0F, 0F, 2F, 0.25F, 0F, 0.1846F, 0.5979F, 0.375F, 0F, -0.0665F, -2.2177F, 0.5F, 0F, 1.3563F, -4.3474F, 0.625F, 0F, 0.1047F, -1.6556F, 0.9167F, 0F, 0F, -1F, 1.125F, 0F, 0F, 2F),
            new Track("right_leg", ROTATION, 0F, 25.5305F, 11.3125F, 5.3525F, 0.125F, -49.5628F, 7.3556F, 6.7933F, 0.25F, 0F, 0F, 0F, 0.4583F, 0F, 0F, 0F, 0.9167F, 30F, 0F, 0F, 1.0417F, 55F, 0F, 0F, 1.125F, 25.5305F, 11.3125F, 5.3525F),
            new Track("right_leg", POSITION, 0F, 0F, 0.9674F, -3.6578F, 0.125F, 0F, -0.2979F, -0.9411F, 0.25F, 0F, -0.3F, -0.94F, 0.4583F, 0F, -0.3F, 1.06F, 1.125F, 0F, 0.9674F, -3.6578F)
    );

    private static final Clip ATTACK = new Clip(0.7083F, true,

            new Track("upper_body", ROTATION, 0F, 0F, 0F, 0F, 0.0833F, 0F, 45F, 0F, 0.1667F, -115F, 67.5F, -90F, 0.375F, 67.5F, 0F, 0F, 0.5417F, 0F, 45F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("upper_body", POSITION, 0F, 0F, 0F, 0F, 0.0833F, 0F, 0F, 0F, 0.2917F, 0F, -2.7716F, -1.1481F, 0.375F, 0F, 0F, 0F, 0.5417F, 0F, 0F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("upper_body", SCALE, 0F, 1F, 1F, 1F, 0.7083F, 1F, 1F, 1F),
            new Track("head", ROTATION, 0F, 0F, 0F, 0F, 0.1667F, 0F, -45F, 0F, 0.25F, -11.25F, -45F, 0F, 0.2917F, -117.3939F, 76.6331F, -130.1483F, 0.4167F, -45F, -45F, 0F, 0.5F, 60F, -45F, 0F, 0.5833F, 60F, -45F, 0F, 0.625F, 0F, -45F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("head", POSITION, 0F, 0F, 0F, 0F, 0.1667F, 0F, 0F, 0F, 0.4167F, 0F, 0F, 0F, 0.5F, 0.3827F, 0.5133F, -0.7682F, 0.5833F, 0.3827F, 0.5133F, -0.7682F, 0.625F, 0F, 0F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("head", SCALE, 0.1667F, 1F, 1F, 1F, 0.4167F, 1F, 1F, 1F, 0.5F, 1F, 1.2999999523162842F, 1F, 0.625F, 1F, 1F, 1F),
            new Track("right_arm", ROTATION, 0F, 0F, 0F, 0F, 0.1667F, 0F, 0F, 0F, 0.25F, 7.5F, 0F, 0F, 0.4583F, 55F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("right_arm", POSITION, 0F, 0F, 0F, 0F, 0.1667F, 0F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("left_leg", ROTATION, 0F, 0F, 0F, 0F, 0.1667F, 0F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("left_leg", POSITION, 0F, 0F, 0F, 0F, 0.1667F, 0F, 0F, -2F, 0.625F, 0F, 0F, -2F, 0.7083F, 0F, 0F, 0F),
            new Track("right_leg", ROTATION, 0F, 0F, 0F, 0F, 0.1667F, 0F, 45F, 0F, 0.625F, 0F, 45F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("right_leg", POSITION, 0F, 0F, 0F, 0F, 0.1667F, 0.7071F, 0F, 0F, 0.625F, 0.7071F, 0F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("left_arm", ROTATION, 0F, 0F, 0F, 0F, 0.1667F, 0F, 0F, 0F, 0.25F, 10.3453F, 14.7669F, 2.664F, 0.4583F, 57.5F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0.7083F, 0F, 0F, 0F),
            new Track("left_arm", POSITION, 0F, 0F, 0F, 0F, 0.7083F, 0F, 0F, 0F)
    );

    private static final Clip INVULNERABLE = new Clip(0.2917F, false,

            new Track("upper_body", ROTATION, 0F, 0F, 0F, 0F, 0.0833F, -5F, 0F, 0F, 0.1667F, 5F, 0F, 0F, 0.25F, 0F, 0F, 0F),
            new Track("upper_body", POSITION, 0F, 0F, 0F, 0F, 0.0833F, 0F, 0F, 0F, 0.25F, 0F, 0F, 0F),
            new Track("right_arm", ROTATION, 0F, 0F, 0F, 0F, 0.0833F, 17.5F, 0F, 0F, 0.1667F, -15F, 0F, 0F, 0.25F, 0F, 0F, 0F),
            new Track("right_arm", POSITION, 0F, 0F, 0F, 0F, 0.25F, 0F, 0F, 0F),
            new Track("left_arm", ROTATION, 0F, 0F, 0F, 0F, 0.0833F, 20F, 0F, 0F, 0.1667F, -15F, 0F, 0F, 0.25F, 0F, 0F, 0F),
            new Track("left_arm", POSITION, 0F, 0F, 0F, 0F, 0.25F, 0F, 0F, 0F)
    );

    private static final Clip DEATH = new Clip(2.25F, false,

            new Track("upper_body", ROTATION, 0F, 0F, 0F, 0F, 0.0833F, -40F, 0F, 0F, 0.1667F, -5F, 0F, 0F, 0.2917F, 7.5F, 0F, 0F, 0.5833F, 16.25F, 0F, 0F, 0.6667F, 29.0814F, 62.5516F, 26.5771F, 0.75F, 12.2115F, 0F, 0F, 1F, 10.25F, 0F, 0F, 1.0417F, -47.64F, 0F, 0F, 1.125F, 21.96F, 0F, 0F, 1.25F, 12.5F, 0F, 0F, 2.25F, 17.3266F, 7.9022F, -0.1381F),
            new Track("upper_body", POSITION, 0F, 0F, 0F, 0F, 0.0833F, 0F, 0.557F, 1.2659F, 0.1667F, 0F, -2.0889F, -0.3493F, 0.2917F, 0F, 0F, 0F),
            new Track("upper_body", SCALE, 0F, 1F, 1F, 1F, 0.0833F, 1F, 1.100000023841858F, 1F, 0.1667F, 1F, 0.8999999761581421F, 1F, 0.2917F, 1F, 1F, 1F),
            new Track("right_arm", ROTATION, 0F, 0F, 0F, 0F, 0.2917F, -10F, 0F, 0F, 0.5F, 0F, 0F, 0F, 1.25F, -10F, 0F, 0F, 1.5417F, -10F, 0F, 0F, 1.5833F, -12.1479F, -34.3927F, 6.9326F, 1.6667F, -10F, 0F, 0F),
            new Track("right_arm", POSITION, 0F, 0F, 0F, 0F, 0.2917F, 0F, 0F, 0F),
            new Track("left_arm", ROTATION, 0F, 0F, 0F, 0F, 0.2917F, -10F, 0F, 0F, 0.5F, 0F, 0F, 0F, 0.8333F, -4.4444F, 0F, 0F, 0.875F, -26.7402F, -78.831F, 26.3025F, 0.9583F, -5.5556F, 0F, 0F, 1.25F, -10F, 0F, 0F),
            new Track("left_arm", POSITION, 0F, 0F, 0F, 0F, 0.2917F, 0F, 0F, 0F),
            new Track("head", ROTATION, 0F, 0F, 0F, 0F, 0.0833F, -5F, 0F, 0F, 0.2917F, 10F, 0F, 0F, 0.5F, 2.5F, 0F, 0F, 0.5417F, 5.5F, 0F, 0F, 0.5833F, -67.4168F, -12.9552F, -8.0231F, 0.6667F, 8.5F, 0F, 0F, 1F, 10.773F, -29.5608F, -5.3627F, 1.25F, 10F, 0F, 0F, 1.7917F, 10F, 0F, 0F, 1.8333F, 12.9625F, 39.2735F, 8.2901F, 1.9167F, 10F, 0F, 0F),
            new Track("head", POSITION, 0F, 0F, 0F, 0F, 0.2917F, 0F, 0F, 0F)
    );
}
