package sculk.of.ixra.entity;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityMoveHelper;
import net.minecraft.util.math.MathHelper;

final class SculkFishMovement extends EntityMoveHelper {
    private final SculkFishEntity fish;
    SculkFishMovement(SculkFishEntity fish) { super(fish); this.fish = fish; }
    @Override public void onUpdateMoveHelper() {
        if (fish.isInWater()) fish.motionY += .005;
        if (action == Action.MOVE_TO && !fish.getNavigator().noPath()) {
            double dx = posX - fish.posX, dy = posY - fish.posY, dz = posZ - fish.posZ;
            float yaw = (float)(MathHelper.atan2(dz, dx) * 180 / Math.PI) - 90;
            fish.rotationYaw = limitAngle(fish.rotationYaw, yaw, 10);
            fish.renderYawOffset = fish.rotationYaw; fish.rotationYawHead = fish.rotationYaw;
            float velocity = (float)(speed * fish.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue());
            if (fish.isInWater()) {
                fish.setAIMoveSpeed((float)fish.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue());
                float pitch = MathHelper.clamp(MathHelper.wrapDegrees(-(float)(MathHelper.atan2(dy, Math.sqrt(dx*dx+dz*dz))*180/Math.PI)), -85, 85);
                fish.rotationPitch = limitAngle(fish.rotationPitch, pitch, 5);
                fish.moveForward = MathHelper.cos(fish.rotationPitch * .017453292F) * velocity;
                fish.motionY += velocity * dy * .01;
            } else fish.setAIMoveSpeed(velocity * .05F);
        } else { fish.setAIMoveSpeed(0); fish.moveForward = 0; }
    }
}
