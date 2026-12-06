package sculk.of.ixra.entity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.*;
import net.minecraft.entity.monster.EntityWitherSkeleton;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/** The upstream procedure graphs expressed in 1.12 server ticks. */
public final class EntityBehavior {
    /** FFD EntityWarden releases SONIC at animation age 34, after its charge. */
    public static final int SONIC_WINDUP_TICKS = 34;
    private static final Map<EntityLivingBase, List<Pending>> PENDING = new WeakHashMap<>();
    private EntityBehavior() { }

    private static final class Pending {
        final long time;
        final Runnable action;
        Pending(long time, Runnable action) { this.time = time; this.action = action; }
    }

    public static void later(EntityLivingBase entity, int ticks, Runnable action) {
        PENDING.computeIfAbsent(entity, key -> new ArrayList<>()).add(new Pending(entity.world.getTotalWorldTime() + ticks, action));
    }

    public static SoundEvent sound(String id) {
        SoundEvent result = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(id));
        if (result == null) result = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("farmers_future_delight", id));
        return result == null ? SoundEvents.ENTITY_GENERIC_HURT : result;
    }

    public static Potion darkness() {
        Potion value = ForgeRegistries.POTIONS.getValue(new ResourceLocation("farmers_future_delight", "darkness"));
        return value == null ? MobEffects.BLINDNESS : value;
    }

    static void effect(EntityLivingBase entity, Potion potion, int ticks, int level) {
        entity.addPotionEffect(new PotionEffect(potion, ticks, level));
    }

    public static void tick(EntityLivingBase entity) {
        if (entity.world.isRemote) return;
        List<Pending> entries = PENDING.get(entity);
        if (entries != null) {
            List<Runnable> ready = new ArrayList<>();
            for (Iterator<Pending> it = entries.iterator(); it.hasNext();) {
                Pending pending = it.next();
                if (pending.time <= entity.world.getTotalWorldTime()) { ready.add(pending.action); it.remove(); }
            }
            for (Runnable action : ready) if (entity.isEntityAlive()) action.run();
            if (entries.isEmpty()) PENDING.remove(entity);
        }
        if (entity instanceof SculkFishEntity) {
            if (entity.isInWater()) entity.setAir(300);
            else if (entity.ticksExisted % 20 == 0) entity.attackEntityFrom(DamageSource.GENERIC, 1);
            return;
        }
        if (entity instanceof SculkCreeperEntity) {
            SculkCreeperEntity creeper = (SculkCreeperEntity) entity;
            // The source bom animation deliberately shakes. Only play it during a real fuse countdown.
            creeper.setAnimation(creeper.getCreeperState() > 0 || creeper.hasIgnited() ? "bom" : "empty");
            // Upstream applies these effects to the creeper itself, rather than each nearby entity.
            if (creeper.getCreeperState() == 1) {
                effect(entity, darkness(), 80, 2); effect(entity, MobEffects.SLOWNESS, 80, 2);
            } else creeper.clearActivePotions();
            return;
        }
        if (!(entity instanceof SculkBoss1TEntity || entity instanceof RadioactiveWardenEntity || entity instanceof ShadowHunterEntity)) return;
        EntityLiving mob = (EntityLiving) entity;
        int ai = entity.getEntityData().getInteger("AI");
        if (mob.getAttackTarget() != null) ai++;
        entity.getEntityData().setInteger("AI", ai);
        if (entity instanceof SculkBoss1TEntity) golem(mob, ai);
        else if (entity instanceof RadioactiveWardenEntity) radioactive(mob, ai);
        else hunter(mob, ai);
    }

    private static void advance(EntityLiving entity) {
        entity.getEntityData().setInteger("AI", entity.getEntityData().getInteger("AI") + 1);
    }

    private static void animate(EntityLivingBase entity, String name) { ((SculkAnimated) entity).setAnimation(name); }
    private static void trigger(EntityLivingBase entity, String name) { ((SculkAnimated) entity).restartAnimation(name); }

    private static void area(EntityLiving boss, Vec3d origin, double radius, float damage, boolean poison) {
        for (EntityLivingBase target : boss.world.getEntitiesWithinAABB(EntityLivingBase.class,
                new AxisAlignedBB(origin.x, origin.y, origin.z, origin.x, origin.y, origin.z).grow(radius))) {
            if (target == boss) continue;
            target.addVelocity(.5, 1, .5);
            target.attackEntityFrom(DamageSource.GENERIC, damage);
            if (poison) effect(target, MobEffects.POISON, 120, 1);
        }
    }

    private static void summon(EntityLiving boss, EntityLiving child, double offset) {
        child.setLocationAndAngles(boss.posX + offset, boss.posY, boss.posZ, boss.rotationYaw, 0);
        child.onInitialSpawn(boss.world.getDifficultyForLocation(new BlockPos(child)), null);
        boss.world.spawnEntity(child);
    }

    private static void golem(EntityLiving boss, int ai) {
        if (ai == 60) { effect(boss, MobEffects.SPEED, 60, 1); advance(boss); }
        if (ai == 180) { effect(boss, MobEffects.SLOWNESS, 120, 3); effect(boss, MobEffects.REGENERATION, 120, 2); advance(boss); }
        if (ai == 230) {
            effect(boss, MobEffects.RESISTANCE, 120, 1); effect(boss, MobEffects.SLOWNESS, 120, 1);
            if (boss.getHealth() > 275) {
                trigger(boss, "sald\u0131r\u0131"); Vec3d origin = boss.getPositionVector();
                later(boss, 20, () -> area(boss, origin, 7, 18, false));
            }
            if (boss.getHealth() < 275) {
                effect(boss, MobEffects.SPEED, 60, 1); effect(boss, MobEffects.RESISTANCE, 60, 2);
                effect(boss, MobEffects.REGENERATION, 120, 1); effect(boss, MobEffects.STRENGTH, 120, 1);
            }
            advance(boss);
        }
        if (ai == 300) { summon(boss, new SculkCreakingEntity(boss.world), 0); summon(boss, new EntityWitherSkeleton(boss.world), 0); advance(boss); }
        if (ai == 360) boss.getEntityData().setInteger("AI", 0);
    }

    private static void shield(EntityLiving boss, float threshold, int resistance) {
        if (boss.getHealth() < threshold) {
            // This helper is called once at each skill-counter threshold, not every shield tick.
            trigger(boss, boss instanceof ShadowHunterEntity ? "animation.ShadowHunter.shield" : "kalkan");
            effect(boss, MobEffects.SLOWNESS, 200, 6); effect(boss, MobEffects.RESISTANCE, 200, resistance);
        }
    }

    private static void radioactive(EntityLiving boss, int ai) {
        if (ai == 60) { shield(boss, 50, 2); effect(boss, MobEffects.HASTE, 60, 1); effect(boss, MobEffects.STRENGTH, 60, 1); advance(boss); }
        if (ai == 180) { shield(boss, 30, 2); effect(boss, MobEffects.SPEED, 60, 1); advance(boss); }
        if (ai == 230) {
            effect(boss, MobEffects.RESISTANCE, 120, 1); effect(boss, MobEffects.SLOWNESS, 120, 1);
            if (boss.getHealth() > 100) {
                trigger(boss, "yer"); Vec3d origin = boss.getPositionVector();
                later(boss, 20, () -> area(boss, origin, 8, 16, true));
            }
            if (boss.getHealth() < 275) { effect(boss, MobEffects.RESISTANCE, 60, 2); effect(boss, MobEffects.STRENGTH, 120, 2); advance(boss); }
        }
        if (ai == 300) {
            shield(boss, 50, 2); boss.getEntityData().setInteger("AI", 301);
            for (int offset : new int[]{1, -1}) { SculkCreakingEntity child = new SculkCreakingEntity(boss.world); child.setTexture("sculkcrakingradioactive"); summon(boss, child, offset); }
            for (SculkCreakingEntity child : boss.world.getEntitiesWithinAABB(SculkCreakingEntity.class, boss.getEntityBoundingBox().grow(8))) child.setTexture("sculkcrakingradioactive");
            advance(boss);
        }
        if (ai == 360) { shield(boss, 225, 6); if (boss.getHealth() < 225) effect(boss, MobEffects.REGENERATION, 200, 1); advance(boss); }
        if (ai == 420) {
            advance(boss);
            // FFD's full sonic clip includes the charge. Start its synced
            // clock now; delaying it by 20 made damage precede the emission.
            trigger(boss, "sonic");
            boss.playSound(sound("entity.warden.sonic_charge"), 3F, 1F);
            Vec3d start = boss.getPositionEyes(1), direction = boss.getLookVec();
            List<Vec3d> centers = new ArrayList<>();
            List<EntityLivingBase> targets = new ArrayList<>();
            for (int step = 1; step <= 12; step++) {
                Vec3d end = start.add(direction.scale(step));
                RayTraceResult hit = boss.world.rayTraceBlocks(start, end, false, true, false);
                Vec3d center = hit == null ? end : hit.hitVec;
                centers.add(center);
                for (EntityLivingBase target : boss.world.getEntitiesWithinAABB(EntityLivingBase.class,
                        new AxisAlignedBB(center.x, center.y, center.z, center.x, center.y, center.z).grow(6)))
                    if (target != boss) targets.add(target);
            }
            // Keep AS's twelve beam samples, target selection, range, damage
            // and poison. Particle emission and damage share FFD's release tick.
            later(boss, SONIC_WINDUP_TICKS, () -> {
                boss.playSound(sound("entity.warden.sonic_boom"), 3F, 1F);
                for (Vec3d center : centers) sculk.of.ixra.combat.LegacyParticles.sonic(boss.world, center);
                for (EntityLivingBase target : targets) {
                    target.attackEntityFrom(new DamageSource("sonic_boom").setDamageBypassesArmor(), 14); effect(target, MobEffects.POISON, 120, 1);
                }
            });
        }
        if (ai == 500) { shield(boss, 60, 1); if (boss.getHealth() < 60) effect(boss, MobEffects.REGENERATION, 200, 1); advance(boss); }
        if (ai == 580) boss.getEntityData().setInteger("AI", 0);
    }

    private static void hunter(EntityLiving boss, int ai) {
        if (ai == 60) { shield(boss, 50, 2); effect(boss, MobEffects.HASTE, 60, 1); effect(boss, MobEffects.STRENGTH, 60, 1); advance(boss); }
        if (ai == 180) { shield(boss, 30, 2); effect(boss, MobEffects.HASTE, 200, 1); advance(boss); }
        if (ai == 230) { effect(boss, MobEffects.HASTE, 200, 1); advance(boss); }
        if (ai == 300) { shield(boss, 50, 2); boss.getEntityData().setInteger("AI", 302); }
        if (ai == 360) { shield(boss, 225, 6); if (boss.getHealth() < 225) effect(boss, MobEffects.REGENERATION, 200, 1); advance(boss); }
        if (ai == 420) {
            effect(boss, darkness(), 60, 1);
            kick(boss, 3, 0); later(boss, 25, () -> kick(boss, -3, 0)); later(boss, 50, () -> kick(boss, 0, 3)); advance(boss);
        }
        if (ai == 500) { effect(boss, MobEffects.HASTE, 200, 1); advance(boss); }
        if (ai == 580) { shield(boss, 60, 1); if (boss.getHealth() < 60) effect(boss, MobEffects.REGENERATION, 200, 1); boss.getEntityData().setInteger("AI", 0); }
        if (!boss.isPotionActive(darkness()) && boss.getAttackTarget() != null && boss.motionX * boss.motionX + boss.motionZ * boss.motionZ > 1e-6) {
            animate(boss, boss.world.getEntitiesWithinAABB(EntityPlayer.class, boss.getEntityBoundingBox().grow(2.3)).isEmpty() ? "animation.ShadowHunter.run" : "animation.ShadowHunter.attack2");
            effect(boss, MobEffects.SPEED, 10, 1);
        }
    }

    private static void kick(EntityLiving boss, int x, int z) {
        EntityLivingBase target = boss.getAttackTarget();
        if (target == null || !target.isEntityAlive()) return;
        boss.setPositionAndUpdate(target.posX + x, target.posY, target.posZ + z);
        trigger(boss, "animation.ShadowHunter.Tekme");
        later(boss, 8, () -> { if (target.isEntityAlive()) { target.attackEntityFrom(DamageSource.GENERIC, 4); target.addVelocity(1, .5, 1); } });
    }
}
