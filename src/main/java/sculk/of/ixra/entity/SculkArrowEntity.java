package sculk.of.ixra.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;
import sculk.of.ixra.content.LegacyContent;

public class SculkArrowEntity extends EntityArrow {
    public SculkArrowEntity(World world) { super(world); }
    public SculkArrowEntity(World world, EntityLivingBase shooter) { super(world, shooter); }
    @Override protected ItemStack getArrowStack() { return new ItemStack(LegacyContent.item("sculk_arrow_item")); }
    @Override protected void arrowHit(EntityLivingBase entity) {
        super.arrowHit(entity);
        entity.setArrowCountInEntity(Math.max(0, entity.getArrowCountInEntity()-1));
        entity.addPotionEffect(new PotionEffect(EntityBehavior.darkness(), 80, 1));
        entity.addPotionEffect(new PotionEffect(MobEffects.WITHER, 45, 1));
        entity.addVelocity(.3, .1, .4);
    }
    @Override public void onUpdate() { super.onUpdate(); if (inGround) setDead(); }
    public static SculkArrowEntity shoot(World world, EntityLivingBase shooter, float power) {
        SculkArrowEntity arrow = new SculkArrowEntity(world, shooter);
        arrow.shoot(shooter, shooter.rotationPitch, shooter.rotationYaw, 0, power * 1.8F, 0);
        finish(arrow, shooter); return arrow;
    }
    public static SculkArrowEntity shoot(EntityLivingBase shooter, EntityLivingBase target) {
        SculkArrowEntity arrow = new SculkArrowEntity(shooter.world, shooter);
        double dx=target.posX-shooter.posX, dz=target.posZ-shooter.posZ;
        arrow.shoot(dx, target.posY+target.getEyeHeight()-1.1-arrow.posY+Math.hypot(dx,dz)*.2, dz, 1.8F, 12);
        finish(arrow, shooter); return arrow;
    }
    private static void finish(SculkArrowEntity arrow, EntityLivingBase shooter) {
        arrow.setSilent(true); arrow.setIsCritical(true); arrow.setDamage(4.8); arrow.setKnockbackStrength(1);
        shooter.world.spawnEntity(arrow);
        shooter.world.playSound(null, shooter.posX, shooter.posY, shooter.posZ, EntityBehavior.sound("block.sculk_catalyst.break"), SoundCategory.PLAYERS, 1, 1/(shooter.getRNG().nextFloat()*.5F+1));
    }
}
