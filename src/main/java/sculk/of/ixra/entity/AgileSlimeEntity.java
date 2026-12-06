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

/** Port of upstream AgileSlimeEntity; attributes and immunities retain upstream values. */
public class AgileSlimeEntity extends EntityMob implements SculkGeoAnimated {
    private final SculkGeoAnimation<AgileSlimeEntity> animations = new SculkGeoAnimation<>(this, SculkGeoAnimation.Profile.SLIME);
    @Override public SculkGeoAnimation<?> getSculkAnimations() { return animations; }
    private static final DataParameter<String> TEXTURE = EntityDataManager.createKey(AgileSlimeEntity.class, DataSerializers.STRING);
    private static final DataParameter<String> ANIMATION = EntityDataManager.createKey(AgileSlimeEntity.class, DataSerializers.STRING);
    private static final DataParameter<Integer> ANIMATION_TICK = EntityDataManager.createKey(AgileSlimeEntity.class, DataSerializers.VARINT);
    public AgileSlimeEntity(World world) {
        super(world);
        setSize(1.2F, 1.2F);
        stepHeight = 0.2F;
        experienceValue = 0;
        isImmuneToFire = false;
    }
    @Override protected void entityInit() {
        super.entityInit(); dataManager.register(TEXTURE, "agile_slime");
        dataManager.register(ANIMATION, "empty"); dataManager.register(ANIMATION_TICK, 0);
    }
    @Override protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.3);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(14);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(0);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(1);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(12);
    }
    @Override protected void initEntityAI() {
        tasks.addTask(0, new EntityAISwimming(this));
        tasks.addTask(2, new EntityAIAttackMelee(this, 1.2, false));
        tasks.addTask(3, new EntityAIWander(this, 1));
        tasks.addTask(4, new EntityAILookIdle(this));
        targetTasks.addTask(1, new EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new EntityAINearestAttackableTarget<EntityPlayer>(this, EntityPlayer.class, false));
    }
    @Override public boolean attackEntityFrom(DamageSource source, float amount) {
        if ((source == DamageSource.FALL) || (source == DamageSource.CACTUS) || (source.getImmediateSource() instanceof EntityPotion || source.getImmediateSource() instanceof EntityAreaEffectCloud || source == DamageSource.MAGIC)) return false;
        return super.attackEntityFrom(source, amount);
    }
    @Override protected void dropLoot(boolean hit, int looting, DamageSource source) {
        super.dropLoot(hit, looting, source);
        entityDropItem(new ItemStack(LegacyContent.item("agile_slime_ball")), 0);
    }
    @Override protected ResourceLocation getLootTable() { return LootTableList.EMPTY; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return EntityBehavior.sound("entity.slime.hurt"); }
    @Override protected SoundEvent getDeathSound() { return EntityBehavior.sound("entity.slime.death"); }
    @Override protected void playStepSound(BlockPos pos, net.minecraft.block.Block state) { playSound(EntityBehavior.sound("entity.slime.jump"), .15F, 1); }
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
    @Override public void onDeath(DamageSource cause) {
        super.onDeath(cause);
        if (!world.isRemote) for (int i = 0; i < 3; i++) {
            TinyAgileSlimeEntity child = new TinyAgileSlimeEntity(world);
            child.setLocationAndAngles(posX, posY, posZ, rotationYaw, 0);
            world.spawnEntity(child);
        }
    }
}
