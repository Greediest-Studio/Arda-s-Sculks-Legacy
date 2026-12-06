package sculk.of.ixra.client.entity;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelCreeper;
import net.minecraft.client.model.ModelEnderman;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelSkeleton;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.math.MathHelper;
import sculk.of.ixra.entity.SculkCreeperEntity;
import sculk.of.ixra.entity.SculkEndermanEntity;
import sculk.of.ixra.entity.SculkSkeletonEntity;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.processor.IBone;
import software.bernie.geckolib3.core.snapshot.BoneSnapshot;
import software.bernie.geckolib3.model.provider.data.EntityModelData;

/**
 * Uses Minecraft's model code to pose the existing AS geometry. No Gecko clip,
 * transition or time-based movement selector participates in these three mobs.
 */
public final class VanillaSculkAnimations {
    private final ModelCreeper creeper = new ModelCreeper();
    private final ModelSkeleton skeleton = new ModelSkeleton();
    private final ModelEnderman enderman = new ModelEnderman(0F);
    private final Map<ModelRenderer, float[]> nativeRest = new IdentityHashMap<>();
    private EntitySkeleton skeletonState;

    public VanillaSculkAnimations() {
        remember(creeper); remember(skeleton); remember(enderman);
    }

    public static boolean handles(String file) {
        return "sculkcreeperanimation".equals(file) || "sculkskeleton".equals(file) || "sculkenderman".equals(file);
    }

    public static boolean supports(EntityLiving entity) {
        return entity instanceof SculkCreeperEntity || entity instanceof SculkSkeletonEntity || entity instanceof SculkEndermanEntity;
    }

    /** Returns false only when the entity uses a different animation source. */
    @SuppressWarnings("unchecked")
    public boolean apply(EntityLiving entity, List<IBone> bones, AnimationEvent<?> event, float partial) {
        if (!supports(entity)) return false;
        float limb = event == null ? entity.limbSwing - entity.limbSwingAmount * (1F - partial) : event.getLimbSwing();
        float amount = event == null ? entity.prevLimbSwingAmount + (entity.limbSwingAmount - entity.prevLimbSwingAmount) * partial : event.getLimbSwingAmount();
        amount = Math.min(1F, amount);
        float yaw = MathHelper.wrapDegrees(entity.rotationYawHead - entity.renderYawOffset), pitch = entity.rotationPitch;
        boolean sitting = entity.isRiding() && entity.getRidingEntity().shouldRiderSit();
        if (event != null) {
            List<EntityModelData> data = event.getExtraDataOfType(EntityModelData.class);
            if (!data.isEmpty()) {
                // GeckoLib 3 negates these angles before constructing the event.
                yaw = -data.get(0).netHeadYaw; pitch = -data.get(0).headPitch; sitting = data.get(0).isSitting;
            }
        }
        float age = entity.ticksExisted + partial;
        resetBones(bones);

        if (entity instanceof SculkCreeperEntity) {
            prepare(creeper, entity, sitting, partial);
            creeper.setLivingAnimations(entity, limb, amount, partial);
            creeper.setRotationAngles(limb, amount, age, yaw, pitch, .0625F, entity);
            part(bones, "Head", creeper.head, 0, 6, 0);
            part(bones, "Body", creeper.body, 0, 6, 0);
            part(bones, "leg0", creeper.leg1, -2, 18, 4);
            part(bones, "leg1", creeper.leg2, 2, 18, 4);
            part(bones, "leg2", creeper.leg3, -2, 18, -4);
            part(bones, "leg3", creeper.leg4, 2, 18, -4);
            return true;
        }
        if (entity instanceof SculkSkeletonEntity) {
            // ModelSkeleton casts to AbstractSkeleton. Supply an unspawned,
            // never-ticked native state carrier, not a second gameplay entity.
            if (skeletonState == null || skeletonState.world != entity.world) skeletonState = new EntitySkeleton(entity.world);
            copySkeletonState(entity, partial);
            prepare(skeleton, entity, sitting, partial);
            skeleton.isSneak = entity.isSneaking();
            skeleton.setLivingAnimations(skeletonState, limb, amount, partial);
            skeleton.setRotationAngles(limb, amount, age, yaw, pitch, .0625F, skeletonState);
            biped(bones, skeleton, false);
            return true;
        }
        prepare(enderman, entity, sitting, partial);
        enderman.isSneak = entity.isSneaking();
        enderman.isCarrying = ((EntityEnderman) entity).getHeldBlockState() != null;
        enderman.isAttacking = ((EntityEnderman) entity).isScreaming();
        enderman.setLivingAnimations(entity, limb, amount, partial);
        enderman.setRotationAngles(limb, amount, age, yaw, pitch, .0625F, entity);
        biped(bones, enderman, true);
        return true;
    }

    public boolean apply(EntityLiving entity, List<IBone> bones, AnimationEvent<?> event) {
        return apply(entity, bones, event, event == null ? 0F : event.getPartialTick());
    }

    /** Same posed arm and skeleton-specific grip correction used by vanilla's held-item layer. */
    public void postRenderSkeletonArm(float scale, EnumHandSide side) {
        skeleton.postRenderArm(scale, side);
    }

    private void copySkeletonState(EntityLiving entity, float partial) {
        // The ranged goal synchronises its complete aiming period, before the
        // first arrow and between shots. A short post-shot clip cannot carry
        // this state and made the old adapter raise the bow only on release.
        boolean shooting = ((SculkSkeletonEntity) entity).isAimingBow();
        skeletonState.motionX = entity.motionX; skeletonState.motionY = entity.motionY; skeletonState.motionZ = entity.motionZ;
        skeletonState.swingingHand = entity.swingingHand == null ? EnumHand.MAIN_HAND : entity.swingingHand;
        skeletonState.setLeftHanded(entity.getPrimaryHand() == EnumHandSide.LEFT);
        skeletonState.setSneaking(entity.isSneaking());
        skeletonState.setSwingingArms(shooting || entity.isSwingInProgress || entity.getSwingProgress(partial) > 0F);
        ItemStack main = entity.getHeldItemMainhand();
        skeletonState.setHeldItem(EnumHand.MAIN_HAND, shooting && main.isEmpty() ? new ItemStack(Items.BOW) : main.copy());
        skeletonState.setHeldItem(EnumHand.OFF_HAND, entity.getHeldItemOffhand().copy());
    }

    private void prepare(ModelBase model, EntityLiving entity, boolean sitting, float partial) {
        // Native models are shared by the renderer too; reset every mutable
        // ModelRenderer before computing the next entity's complete pose.
        for (ModelRenderer part : model.boxList) {
            float[] rest = nativeRest.get(part);
            part.rotationPointX = rest[0]; part.rotationPointY = rest[1]; part.rotationPointZ = rest[2];
            part.rotateAngleX = rest[3]; part.rotateAngleY = rest[4]; part.rotateAngleZ = rest[5];
        }
        model.swingProgress = entity.getSwingProgress(partial);
        model.isRiding = sitting; model.isChild = entity.isChild();
    }

    private void remember(ModelBase model) {
        for (ModelRenderer part : model.boxList)
            nativeRest.put(part, new float[]{part.rotationPointX, part.rotationPointY, part.rotationPointZ,
                    part.rotateAngleX, part.rotateAngleY, part.rotateAngleZ});
    }

    private static void biped(List<IBone> bones, ModelBiped model, boolean isEnderman) {
        if (isEnderman) {
            // Native anger lifts a single solid head by five model units. AS
            // has two jaws: keep the lower jaw attached to the neck and express
            // that opening through the upper jaw's rear hinge instead.
            part(bones, "Head", model.bipedHead, 0, model.bipedHead.rotationPointY, 0);
            float opening = MathHelper.clamp((-13F - model.bipedHead.rotationPointY) / 5F, 0F, 1F);
            for (IBone bone : bones) if ("ustkafa".equals(bone.getName()))
                bone.setRotationX(bone.getInitialSnapshot().rotationValueX + opening * (float) Math.toRadians(15D));
            part(bones, "Body", model.bipedBody, 0, -14, 0);
            part(bones, "RightArm", model.bipedRightArm, -5, -12, 0);
            part(bones, "LeftArm", model.bipedLeftArm, 5, -12, 0);
            part(bones, "RightLeg", model.bipedRightLeg, -2, -5, 0);
            part(bones, "LeftLeg", model.bipedLeftLeg, 2, -5, 0);
        } else {
            part(bones, "Head", model.bipedHead, 0, 0, 0);
            part(bones, "Body", model.bipedBody, 0, 0, 0);
            part(bones, "RightArm", model.bipedRightArm, -5, 2, 0);
            part(bones, "LeftArm", model.bipedLeftArm, 5, 2, 0);
            part(bones, "RightLeg", model.bipedRightLeg, -2, 12, .1F);
            part(bones, "LeftLeg", model.bipedLeftLeg, 2, 12, .1F);
        }
    }

    private static void resetBones(List<IBone> bones) {
        for (IBone bone : bones) {
            BoneSnapshot rest = bone.getInitialSnapshot();
            bone.setRotationX(rest.rotationValueX); bone.setRotationY(rest.rotationValueY); bone.setRotationZ(rest.rotationValueZ);
            bone.setPositionX(rest.positionOffsetX); bone.setPositionY(rest.positionOffsetY); bone.setPositionZ(rest.positionOffsetZ);
            bone.setScaleX(rest.scaleValueX); bone.setScaleY(rest.scaleValueY); bone.setScaleZ(rest.scaleValueZ);
        }
    }

    private static void part(List<IBone> bones, String name, ModelRenderer nativePart, float restX, float restY, float restZ) {
        for (IBone bone : bones) if (bone.getName().equals(name)) {
            BoneSnapshot rest = bone.getInitialSnapshot();
            // ModelRenderer is rendered through scale(-1,-1,1). Gecko has
            // positive Y and reflected X, and its positionX is negated again
            // by MatrixStack.translate(GeoBone). Preserve these conventions.
            bone.setRotationX(rest.rotationValueX - nativePart.rotateAngleX);
            bone.setRotationY(rest.rotationValueY - nativePart.rotateAngleY);
            bone.setRotationZ(rest.rotationValueZ + nativePart.rotateAngleZ);
            bone.setPositionX(rest.positionOffsetX + nativePart.rotationPointX - restX);
            bone.setPositionY(rest.positionOffsetY - nativePart.rotationPointY + restY);
            bone.setPositionZ(rest.positionOffsetZ + nativePart.rotationPointZ - restZ);
            return;
        }
    }
}
