package sculk.of.ixra.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.Vec3d;

/** Free flight with the same target charge and random wandering as the upstream ghost. */
final class SculkGhostFlight extends EntityAIBase {
    private final SculkGhostEntity ghost;
    private Vec3d destination;
    SculkGhostFlight(SculkGhostEntity ghost) { this.ghost = ghost; setMutexBits(3); }
    @Override public boolean shouldExecute() { return true; }
    @Override public void updateTask() {
        ghost.setNoGravity(true);
        EntityLivingBase target = ghost.getAttackTarget();
        if (target != null) {
            destination = target.getPositionEyes(1);
            ghost.getLookHelper().setLookPositionWithEntity(target, 30, 30);
            if (ghost.getEntityBoundingBox().intersects(target.getEntityBoundingBox()) && ghost.ticksExisted % 20 == 0) {
                ghost.swingArm(EnumHand.MAIN_HAND);
                ghost.attackEntityAsMob(target);
            }
        } else if (destination == null || ghost.getDistanceSq(destination.x, destination.y, destination.z) < 2 || ghost.ticksExisted % 20 == 0) {
            destination = ghost.getPositionVector().add((ghost.getRNG().nextFloat()*2-1)*16, (ghost.getRNG().nextFloat()*2-1)*16, (ghost.getRNG().nextFloat()*2-1)*16);
        }
        Vec3d delta = destination.subtract(ghost.getPositionVector()).normalize().scale(.2);
        ghost.motionX += (delta.x - ghost.motionX) * .2;
        ghost.motionY += (delta.y - ghost.motionY) * .2;
        ghost.motionZ += (delta.z - ghost.motionZ) * .2;
    }
}
