package sculk.of.ixra.entity;

import net.minecraft.entity.*;
import net.minecraft.entity.ai.*;
import net.minecraft.entity.monster.*;
import net.minecraft.entity.player.*;
import net.minecraft.entity.projectile.*;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.*;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.*;
import net.minecraft.world.storage.loot.LootTableList;
import sculk.of.ixra.content.LegacyContent;

/** Port of upstream SculkSkeletonEntity; attributes and immunities retain upstream values. */
public class SculkSkeletonEntity extends EntityMob implements SculkGeoAnimated, IRangedAttackMob {
    private final SculkGeoAnimation<SculkSkeletonEntity> animations = new SculkGeoAnimation<>(this, SculkGeoAnimation.Profile.SKELETON);
    @Override public SculkGeoAnimation<?> getSculkAnimations() { return animations; }
    private static final DataParameter<String> TEXTURE = EntityDataManager.createKey(SculkSkeletonEntity.class, DataSerializers.STRING);
    private static final DataParameter<String> ANIMATION = EntityDataManager.createKey(SculkSkeletonEntity.class, DataSerializers.STRING);
    private static final DataParameter<Integer> ANIMATION_TICK = EntityDataManager.createKey(SculkSkeletonEntity.class, DataSerializers.VARINT);
    private static final DataParameter<Boolean> AIMING_BOW = EntityDataManager.createKey(SculkSkeletonEntity.class, DataSerializers.BOOLEAN);
    public SculkSkeletonEntity(World world) {
        super(world);
        setSize(0.66F, 1.98F);
        stepHeight = 0.3F;
        experienceValue = 8;
        isImmuneToFire = true;
        equipBow();
    }
    @Override protected void entityInit() {
        super.entityInit(); dataManager.register(TEXTURE, "2skeletonsculk");
        dataManager.register(ANIMATION, "empty"); dataManager.register(ANIMATION_TICK, 0);
        dataManager.register(AIMING_BOW, false);
    }
    @Override protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.3);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(16);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(0);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(3);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(16);
    }
    @Override protected void initEntityAI() {
        tasks.addTask(0, new EntityAISwimming(this));
        tasks.addTask(1, new AimedRangedAttack(this));
        tasks.addTask(2, new EntityAIAttackMelee(this, 1.2, false));
        tasks.addTask(3, new EntityAIWander(this, 1));
        tasks.addTask(4, new EntityAILookIdle(this));
        targetTasks.addTask(1, new EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new EntityAINearestAttackableTarget<EntityPlayer>(this, EntityPlayer.class, false));
    }
    @Override public boolean attackEntityAsMob(Entity target) {
        boolean hit = super.attackEntityAsMob(target);
        if (hit && target instanceof EntityLivingBase) ((EntityLivingBase) target).knockBack(this, 0.3F * .5F, Math.sin(rotationYaw * Math.PI / 180), -Math.cos(rotationYaw * Math.PI / 180));
        return hit;
    }
    @Override public boolean attackEntityFrom(DamageSource source, float amount) {
        if ((source == DamageSource.IN_FIRE) || (source.getImmediateSource() instanceof EntityPotion || source.getImmediateSource() instanceof EntityAreaEffectCloud || source == DamageSource.MAGIC)) return false;
        return super.attackEntityFrom(source, amount);
    }
    @Override protected ResourceLocation getLootTable() { return new ResourceLocation("sculks_of_arda", "entities/sculk_skeleton"); }
    @Override protected SoundEvent getAmbientSound() { return EntityBehavior.sound("entity.skeleton.ambient"); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return EntityBehavior.sound("entity.skeleton.hurt"); }
    @Override protected SoundEvent getDeathSound() { return EntityBehavior.sound("entity.skeleton.death"); }
    @Override protected void playStepSound(BlockPos pos, net.minecraft.block.Block state) { playSound(EntityBehavior.sound("entity.skeleton.step"), .15F, 1); }
    @Override public String getTexture() { return dataManager.get(TEXTURE); }
    @Override public void setTexture(String texture) { dataManager.set(TEXTURE, texture); }
    @Override public String getAnimation() { return dataManager.get(ANIMATION); }
    @Override public int getAnimationTick() { return dataManager.get(ANIMATION_TICK); }
    @Override public void setAnimation(String animation) {
        if (!animation.equals(getAnimation())) {
            dataManager.set(ANIMATION, animation);
            dataManager.set(ANIMATION_TICK, (int) world.getTotalWorldTime());
        }
    }
    @Override public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag); tag.setString("Texture", getTexture());
    }
    @Override public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag); if (tag.hasKey("Texture")) setTexture(tag.getString("Texture"));
        // Earlier AS versions only had a bow baked into the mesh. Give saved
        // skeletons the real held item too, so native aiming and item poses work.
        if (getHeldItemMainhand().isEmpty()) equipBow();
    }
    @Override public void onLivingUpdate() {
        super.onLivingUpdate();
        EntityBehavior.tick(this);
        if (!world.isRemote && (!isEntityAlive() || getAttackTarget() == null || !getAttackTarget().isEntityAlive())) {
            setSwingingArms(false);
            resetActiveHand();
        }
    }
    @Override public void attackEntityWithRangedAttack(EntityLivingBase target, float distanceFactor) {
        resetActiveHand();
        SculkArrowEntity.shoot(this, target);
        restartAnimation("yay");
    }
    @Override public void setSwingingArms(boolean value) { dataManager.set(AIMING_BOW, value); }
    public boolean isAimingBow() { return dataManager.get(AIMING_BOW); }
    private void equipBow() {
        setHeldItem(EnumHand.MAIN_HAND, new ItemStack(LegacyContent.item("sculk_bow")));
        setDropChance(EntityEquipmentSlot.MAINHAND, 0F);
    }

    /** Keep the original shot interval, while synchronising the whole aim period. */
    private static final class AimedRangedAttack extends EntityAIAttackRanged {
        private final SculkSkeletonEntity skeleton;
        AimedRangedAttack(SculkSkeletonEntity skeleton) {
            super(skeleton, 1.25D, 60, 10F);
            this.skeleton = skeleton;
        }
        @Override public void startExecuting() {
            super.startExecuting();
            skeleton.setSwingingArms(true);
            skeleton.setActiveHand(EnumHand.MAIN_HAND);
        }
        @Override public void updateTask() {
            super.updateTask();
            EntityLivingBase target = skeleton.getAttackTarget();
            boolean aiming = target != null && target.isEntityAlive();
            skeleton.setSwingingArms(aiming);
            if (aiming && !skeleton.isHandActive()) skeleton.setActiveHand(EnumHand.MAIN_HAND);
        }
        @Override public void resetTask() {
            super.resetTask();
            skeleton.setSwingingArms(false);
            skeleton.resetActiveHand();
        }
    }
    @Override public boolean canBePushed() { return false; }
    @Override protected void collideWithEntity(Entity other) { }
}
