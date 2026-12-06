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

/** Port of upstream SculkFishEntity; attributes and immunities retain upstream values. */
public class SculkFishEntity extends EntityCreature implements SculkAnimated {
    private static final DataParameter<String> TEXTURE = EntityDataManager.createKey(SculkFishEntity.class, DataSerializers.STRING);
    private static final DataParameter<String> ANIMATION = EntityDataManager.createKey(SculkFishEntity.class, DataSerializers.STRING);
    private static final DataParameter<Integer> ANIMATION_TICK = EntityDataManager.createKey(SculkFishEntity.class, DataSerializers.VARINT);
    public SculkFishEntity(World world) {
        super(world);
        setSize(0.7F, 0.4F);
        stepHeight = 0.6F;
        experienceValue = 0;
        isImmuneToFire = false;
        navigator = new net.minecraft.pathfinding.PathNavigateSwimmer(this, world);
        moveHelper = new SculkFishMovement(this);
        setPathPriority(net.minecraft.pathfinding.PathNodeType.WATER, 0);
    }
    @Override protected void entityInit() {
        super.entityInit(); dataManager.register(TEXTURE, "sculkfish");
        dataManager.register(ANIMATION, "empty"); dataManager.register(ANIMATION_TICK, 0);
    }
    @Override protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.3);
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(10);
        getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(0);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(3);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(16);
    }
    @Override protected void initEntityAI() {
        tasks.addTask(1, new SculkFishSwim(this));
        tasks.addTask(2, new EntityAIPanic(this, 6.5));
    }
    @Override protected void dropLoot(boolean hit, int looting, DamageSource source) {
        super.dropLoot(hit, looting, source);
        entityDropItem(new ItemStack(LegacyContent.item("ancientnautilusshell")), 0);
    }
    @Override protected ResourceLocation getLootTable() { return LootTableList.EMPTY; }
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
    @Override public boolean canBreatheUnderwater() { return true; }
    @Override public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) { return type == EnumCreatureType.WATER_CREATURE && !(forSpawnCount && isNoDespawnRequired()); }
    @Override public boolean isNotColliding() { return world.checkNoEntityCollision(getEntityBoundingBox(), this); }
    @Override public boolean getCanSpawnHere() { return isInWater() && world.getBlockState(new BlockPos(this).up()).getMaterial() == net.minecraft.block.material.Material.WATER; }
    @Override public void travel(float strafe, float vertical, float forward) {
        if (isServerWorld() && isInWater()) {
            moveRelative(strafe, vertical, forward, .02F);
            move(MoverType.SELF, motionX, motionY, motionZ);
            motionX *= .9; motionY *= .9; motionZ *= .9;
        } else super.travel(strafe, vertical, forward);
    }
}
