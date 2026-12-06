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

/** Port of upstream SculkEndermanEntity; attributes and immunities retain upstream values. */
public class SculkEndermanEntity extends EntityEnderman implements SculkGeoAnimated {
    private final SculkGeoAnimation<SculkEndermanEntity> animations = new SculkGeoAnimation<>(this, SculkGeoAnimation.Profile.ENDERMAN);
    @Override public SculkGeoAnimation<?> getSculkAnimations() { return animations; }
    private static final DataParameter<String> TEXTURE = EntityDataManager.createKey(SculkEndermanEntity.class, DataSerializers.STRING);
    private static final DataParameter<String> ANIMATION = EntityDataManager.createKey(SculkEndermanEntity.class, DataSerializers.STRING);
    private static final DataParameter<Integer> ANIMATION_TICK = EntityDataManager.createKey(SculkEndermanEntity.class, DataSerializers.VARINT);
    public SculkEndermanEntity(World world) {
        super(world);
        setSize(0.6F, 3F);
        stepHeight = 0.4F;
        experienceValue = 8;
        isImmuneToFire = true;
    }
    @Override protected void entityInit() {
        super.entityInit(); dataManager.register(TEXTURE, "sculkenderman");
        dataManager.register(ANIMATION, "empty"); dataManager.register(ANIMATION_TICK, 0);
    }
    @Override protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.3);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(40);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(0);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(3);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(16);
    }
    @Override public boolean attackEntityAsMob(Entity target) {
        boolean hit = super.attackEntityAsMob(target);
        if (hit && target instanceof EntityLivingBase) ((EntityLivingBase) target).knockBack(this, 0.2F * .5F, Math.sin(rotationYaw * Math.PI / 180), -Math.cos(rotationYaw * Math.PI / 180));
        return hit;
    }
    @Override public boolean attackEntityFrom(DamageSource source, float amount) {
        if ((source == DamageSource.IN_FIRE) || (source.getImmediateSource() instanceof EntityPotion || source.getImmediateSource() instanceof EntityAreaEffectCloud || source == DamageSource.MAGIC)) return false;
        return super.attackEntityFrom(source, amount);
    }
    @Override protected ResourceLocation getLootTable() { return new ResourceLocation("sculks_of_arda", "entities/sculk_enderman"); }
    @Override protected SoundEvent getAmbientSound() { return EntityBehavior.sound("entity.enderman.ambient"); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return EntityBehavior.sound("entity.enderman.hurt"); }
    @Override protected SoundEvent getDeathSound() { return EntityBehavior.sound("entity.enderman.death"); }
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
}
