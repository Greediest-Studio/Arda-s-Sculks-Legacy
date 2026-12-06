package sculk.of.ixra.client.entity;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;
import sculk.of.ixra.entity.SculkGeoAnimated;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.BoneSnapshot;
import software.bernie.geckolib3.model.AnimatedGeoModel;
import software.bernie.geckolib3.model.provider.data.EntityModelData;

/** The original models and animations, evaluated by the 1.12.2 GeckoLib engine. */
public final class SculkGeckoModel<T extends EntityLiving & SculkGeoAnimated> extends AnimatedGeoModel<T> {
    private final ResourceLocation geometry, animations;
    private final String headBone;
    private final VanillaSculkAnimations vanillaAnimations;
    private final FfdSculkAnimations ffdAnimations;
    private final VanillaCreakingAnimations creakingAnimations;
    private final Map<T, EntityPose> entityPoses = new WeakHashMap<>();

    public SculkGeckoModel(String file) {
        vanillaAnimations = VanillaSculkAnimations.handles(file) ? new VanillaSculkAnimations() : null;
        ffdAnimations = FfdSculkAnimations.handles(file) ? new FfdSculkAnimations() : null;
        creakingAnimations = VanillaCreakingAnimations.handles(file) ? new VanillaCreakingAnimations() : null;
        geometry = new ResourceLocation("sculks_of_arda", "geo/" + file + ".geo.json");
        animations = new ResourceLocation("sculks_of_arda", "animations/" + file + ".animation.json");
        switch (file) {
            case "sculkcreeperanimation":
            case "sculkskeleton":
            case "sculkenderman": headBone = "Head"; break;
            case "sculkcreaking":
            case "radioactivewarden":
            case "shadowhunter": headBone = "head"; break;
            default: headBone = null;
        }
    }

    @Override public ResourceLocation getModelLocation(T entity) { return geometry; }
    @Override public ResourceLocation getTextureLocation(T entity) { return LegacyEntityRenderers.texture(entity.getTexture()); }
    @Override public ResourceLocation getAnimationFileLocation(T entity) { return animations; }

    public void postRenderSkeletonArm(float scale, net.minecraft.util.EnumHandSide side) {
        if (vanillaAnimations != null) vanillaAnimations.postRenderSkeletonArm(scale, side);
    }

    @Override public void setLivingAnimations(T entity, Integer instanceId, AnimationEvent event) {
        List<IBone> bones = getAnimationProcessor().getModelRendererList();
        if (vanillaAnimations != null) {
            vanillaAnimations.apply(entity, bones, event);
            return;
        }
        if (ffdAnimations != null) {
            ffdAnimations.apply(entity, bones, event);
            return;
        }
        if (creakingAnimations != null) {
            creakingAnimations.apply(entity, bones, event);
            return;
        }
        EntityPose pose = entityPoses.get(entity);
        if (pose == null || !pose.matches(bones)) {
            pose = new EntityPose(bones);
            entityPoses.put(entity, pose);
        }
        // GeckoLib 3 shares mutable model bones and skips repeated same-tick
        // evaluations. Shadow/main passes can render A, B, A, so restore A's
        // pose before the engine may early-return with B's bones still active.
        // All animation sampling and controller advancement remain GeckoLib's.
        pose.restore();
        super.setLivingAnimations(entity, instanceId, event);
        pose.capture();
        // Match the upstream model's head tracking after its animation pose.
        // GeckoLib 3 supplies angles in its own reflected bone coordinates.
        if (headBone == null || event == null) return;
        IBone head = getAnimationProcessor().getBone(headBone);
        List<EntityModelData> data = event.getExtraDataOfType(EntityModelData.class);
        if (head != null && !data.isEmpty()) {
            head.setRotationX(data.get(0).headPitch * ((float) Math.PI / 180F));
            head.setRotationY(data.get(0).netHeadYaw * ((float) Math.PI / 180F));
        }
    }

    private static final class EntityPose {
        private final IBone[] bones;
        private final float[] values;

        EntityPose(List<IBone> source) {
            bones = source.toArray(new IBone[0]);
            values = new float[bones.length * 9];
            for (int index = 0; index < bones.length; index++) {
                BoneSnapshot initial = bones[index].getInitialSnapshot();
                int at = index * 9;
                values[at] = initial.rotationValueX; values[at + 1] = initial.rotationValueY; values[at + 2] = initial.rotationValueZ;
                values[at + 3] = initial.positionOffsetX; values[at + 4] = initial.positionOffsetY; values[at + 5] = initial.positionOffsetZ;
                values[at + 6] = initial.scaleValueX; values[at + 7] = initial.scaleValueY; values[at + 8] = initial.scaleValueZ;
            }
        }

        boolean matches(List<IBone> source) {
            if (bones.length != source.size()) return false;
            for (int index = 0; index < bones.length; index++) if (bones[index] != source.get(index)) return false;
            return true;
        }

        void restore() {
            for (int index = 0; index < bones.length; index++) {
                IBone bone = bones[index]; int at = index * 9;
                bone.setRotationX(values[at]); bone.setRotationY(values[at + 1]); bone.setRotationZ(values[at + 2]);
                bone.setPositionX(values[at + 3]); bone.setPositionY(values[at + 4]); bone.setPositionZ(values[at + 5]);
                bone.setScaleX(values[at + 6]); bone.setScaleY(values[at + 7]); bone.setScaleZ(values[at + 8]);
            }
        }

        void capture() {
            for (int index = 0; index < bones.length; index++) {
                IBone bone = bones[index]; int at = index * 9;
                values[at] = bone.getRotationX(); values[at + 1] = bone.getRotationY(); values[at + 2] = bone.getRotationZ();
                values[at + 3] = bone.getPositionX(); values[at + 4] = bone.getPositionY(); values[at + 5] = bone.getPositionZ();
                values[at + 6] = bone.getScaleX(); values[at + 7] = bone.getScaleY(); values[at + 8] = bone.getScaleZ();
            }
        }
    }
}
