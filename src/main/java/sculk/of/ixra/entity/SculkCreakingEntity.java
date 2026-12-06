package sculk.of.ixra.entity;

import net.minecraft.entity.*;
import net.minecraft.entity.ai.*;
import net.minecraft.entity.monster.*;
import net.minecraft.entity.player.*;
import net.minecraft.entity.projectile.*;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.*;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.*;
import net.minecraft.world.storage.loot.LootTableList;
import sculk.of.ixra.content.LegacyContent;

/** Port of upstream SculkCreakingEntity; attributes and immunities retain upstream values. */
public class SculkCreakingEntity extends EntityZombie implements SculkGeoAnimated {
    private final SculkGeoAnimation<SculkCreakingEntity> animations = new SculkGeoAnimation<>(this, SculkGeoAnimation.Profile.CREAKING);
    @Override public SculkGeoAnimation<?> getSculkAnimations() { return animations; }
    private static final DataParameter<String> TEXTURE = EntityDataManager.createKey(SculkCreakingEntity.class, DataSerializers.STRING);
    private static final DataParameter<String> ANIMATION = EntityDataManager.createKey(SculkCreakingEntity.class, DataSerializers.STRING);
    private static final DataParameter<Integer> ANIMATION_TICK = EntityDataManager.createKey(SculkCreakingEntity.class, DataSerializers.VARINT);
    public SculkCreakingEntity(World world) {
        super(world);
        setSize(0.6F * 1.1F, 2.4F * 1.1F);
        // EntityZombie.setSize only updates its cached adult dimensions after construction.
        multiplySize(1F);
        stepHeight = 0.4F;
        experienceValue = 10;
        isImmuneToFire = true;
    }
    @Override protected void entityInit() {
        super.entityInit(); dataManager.register(TEXTURE, "sculkcraking");
        dataManager.register(ANIMATION, "empty"); dataManager.register(ANIMATION_TICK, 0);
    }
    @Override public void setChildSize(boolean child) {
        setSize(child ? .3F * 1.1F : .6F * 1.1F, child ? .975F * 1.1F : 2.4F * 1.1F);
        multiplySize(1F);
    }
    @Override public float getEyeHeight() { return isChild() ? .93F * 1.1F : height * .85F; }
    @Override protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.2);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(55);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(2);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(8);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(16);
        getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).setBaseValue(8);
    }
    @Override public boolean attackEntityAsMob(Entity target) {
        boolean hit = super.attackEntityAsMob(target);
        if (hit && target instanceof EntityLivingBase) ((EntityLivingBase) target).knockBack(this, 2.6F * .5F, Math.sin(rotationYaw * Math.PI / 180), -Math.cos(rotationYaw * Math.PI / 180));
        return hit;
    }
    @Override public boolean attackEntityFrom(DamageSource source, float amount) {
        if ((source == DamageSource.IN_FIRE) || (source == DamageSource.FALL) || (source == DamageSource.CACTUS) || ("trident".equals(source.damageType)) || (source.getImmediateSource() instanceof EntityArrow)) return false;
        return super.attackEntityFrom(source, amount);
    }
    @Override protected void dropLoot(boolean hit, int looting, DamageSource source) {
        super.dropLoot(hit, looting, source);
        entityDropItem(new ItemStack(LegacyContent.item("rotten_creaking_shell")), 0);
    }
    @Override protected ResourceLocation getLootTable() { return LootTableList.EMPTY; }
    @Override protected SoundEvent getAmbientSound() { return EntityBehavior.sound("entity.warden.ambient"); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return EntityBehavior.sound("entity.warden.hurt"); }
    @Override protected SoundEvent getDeathSound() { return EntityBehavior.sound("entity.warden.death"); }
    @Override protected void playStepSound(BlockPos pos, net.minecraft.block.Block state) { playSound(EntityBehavior.sound("entity.warden.step"), .15F, 1); }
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
    }
    @Override public void onLivingUpdate() {
        super.onLivingUpdate();
        EntityBehavior.tick(this);
    }
    @Override protected void onDeathUpdate() {
        if (++deathTime == 50) {
            if (!world.isRemote && recentlyHit > 0 && canDropLoot() && world.getGameRules().getBoolean("doMobLoot")) {
                int experience = net.minecraftforge.event.ForgeEventFactory.getExperienceDrop(this, attackingPlayer, getExperiencePoints(attackingPlayer));
                while (experience > 0) {
                    int amount = net.minecraft.entity.item.EntityXPOrb.getXPSplit(experience); experience -= amount;
                    world.spawnEntity(new net.minecraft.entity.item.EntityXPOrb(world, posX, posY, posZ, amount));
                }
            }
            setDead();
        }
    }
}
