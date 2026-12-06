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

/** Port of upstream ShadowHunterEntity; attributes and immunities retain upstream values. */
public class ShadowHunterEntity extends EntityZombie implements SculkGeoAnimated {
    private final SculkGeoAnimation<ShadowHunterEntity> animations = new SculkGeoAnimation<>(this, SculkGeoAnimation.Profile.HUNTER);
    @Override public SculkGeoAnimation<?> getSculkAnimations() { return animations; }
    private static final DataParameter<String> TEXTURE = EntityDataManager.createKey(ShadowHunterEntity.class, DataSerializers.STRING);
    private static final DataParameter<String> ANIMATION = EntityDataManager.createKey(ShadowHunterEntity.class, DataSerializers.STRING);
    private static final DataParameter<Integer> ANIMATION_TICK = EntityDataManager.createKey(ShadowHunterEntity.class, DataSerializers.VARINT);
    public ShadowHunterEntity(World world) {
        super(world);
        setSize(0.8F, 3.5F);
        multiplySize(1F);
        stepHeight = 0.5F;
        experienceValue = 150;
        isImmuneToFire = true;
        enablePersistence();
    }
    @Override protected void entityInit() {
        super.entityInit(); dataManager.register(TEXTURE, "shadowhuntertexture");
        dataManager.register(ANIMATION, "empty"); dataManager.register(ANIMATION_TICK, 0);
    }
    @Override protected net.minecraft.pathfinding.PathNavigate createNavigator(World world) {
        return new SculkGroundNavigator(this, world);
    }
    @Override public void setChildSize(boolean child) {
        setSize(child ? .3F : .8F, child ? .975F : 3.5F);
        multiplySize(1F);
    }
    @Override public float getEyeHeight() { return isChild() ? .93F : height * .85F; }
    @Override protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.4);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(740);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(4.4);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(7);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(1000);
        getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE).setBaseValue(101.5);
    }
    @Override public boolean attackEntityAsMob(Entity target) {
        boolean hit = super.attackEntityAsMob(target);
        if (hit && target instanceof EntityLivingBase) ((EntityLivingBase) target).knockBack(this, 2.2F * .5F, Math.sin(rotationYaw * Math.PI / 180), -Math.cos(rotationYaw * Math.PI / 180));
        return hit;
    }
    @Override public boolean attackEntityFrom(DamageSource source, float amount) {
        if ((source == DamageSource.IN_FIRE) || (source == DamageSource.FALL) || (source == DamageSource.DROWN) || (source == DamageSource.LIGHTNING_BOLT) || (source.isExplosion()) || ("trident".equals(source.damageType)) || (source == DamageSource.ANVIL) || (source == DamageSource.WITHER) || ("witherSkull".equals(source.damageType)) || (source.getImmediateSource() instanceof EntityArrow) || (source.getImmediateSource() instanceof EntityWitherSkull) || (source.getImmediateSource() instanceof EntityPotion || source.getImmediateSource() instanceof EntityAreaEffectCloud || source == DamageSource.MAGIC)) return false;
        return super.attackEntityFrom(source, amount);
    }
    @Override protected ResourceLocation getLootTable() { return new ResourceLocation("sculks_of_arda", "entities/shadow_hunter"); }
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
        if (!world.isRemote && (getAttackTarget() == null || !getAttackTarget().isEntityAlive()
                || motionX * motionX + motionZ * motionZ <= 1.0E-6D)) {
            String animation = getAnimation();
            // These are continuous chase states, not queued skill events.
            // Release them when pursuit stops so the next ordinary movement
            // can choose walk without waiting for an obsolete procedure.
            if ("animation.ShadowHunter.run".equals(animation) || "animation.ShadowHunter.attack2".equals(animation))
                setAnimation("empty");
        }
    }
    @Override protected void onDeathUpdate() {
        if (++deathTime == 60) {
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
    private final BossInfoServer bossInfo = new BossInfoServer(getDisplayName(), BossInfo.Color.RED, BossInfo.Overlay.NOTCHED_20);
    @Override public void addTrackingPlayer(EntityPlayerMP player) { super.addTrackingPlayer(player); bossInfo.addPlayer(player); }
    @Override public void removeTrackingPlayer(EntityPlayerMP player) { super.removeTrackingPlayer(player); bossInfo.removePlayer(player); }
    @Override protected void updateAITasks() { super.updateAITasks(); bossInfo.setPercent(getHealth() / getMaxHealth()); bossInfo.setName(getDisplayName()); }
    @Override protected boolean canDespawn() { return false; }
}
