package sculk.of.ixra.entity;

import net.minecraft.entity.EntityLivingBase;
import software.bernie.geckolib3.core.AnimationState;
import software.bernie.geckolib3.core.PlayState;
import software.bernie.geckolib3.core.builder.AnimationBuilder;
import software.bernie.geckolib3.core.controller.AnimationController;
import software.bernie.geckolib3.core.event.predicate.AnimationEvent;
import software.bernie.geckolib3.core.manager.AnimationData;
import software.bernie.geckolib3.core.manager.AnimationFactory;

/**
 * GeckoLib 3 versions of the movement, attacking and procedure controllers in
 * the 1.21.1 entities. GeckoLib owns all sampling, interpolation and bone state.
 */
public final class SculkGeoAnimation<T extends EntityLivingBase & SculkGeoAnimated> {
    public enum Profile {
        GOLEM("yurume", "yasam", "sald\u0131r\u0131normal", "olme", 3),
        CREEPER("yurume", "ambient", null, null, 4),
        CREAKING("yurume", "ambient", "attack", "olme", 4),
        SKELETON("yurume", "ambient", "yay", null, 4),
        ENDERMAN("walk", "ambient", "attack", null, 3),
        SLIME("walk", "ambient", "attack", null, 4),
        WARDEN("walk", "ambient", "attack", "death", 3),
        HUNTER("animation.ShadowHunter.walk", "animation.ShadowHunter.ambient",
                "animation.ShadowHunter.attack", "animation.ShadowHunter.death", 1);

        final String walk, idle, attack, death;
        final int transition;

        Profile(String walk, String idle, String attack, String death, int transition) {
            this.walk = walk;
            this.idle = idle;
            this.attack = attack;
            this.death = death;
            this.transition = transition;
        }
    }

    private final T entity;
    private final Profile profile;
    private final AnimationFactory factory;
    private AnimationController<T> procedureController;
    private String procedure = "empty";
    private int procedureEpoch = Integer.MIN_VALUE;
    private boolean procedureStarted, procedureFinished;
    private boolean previousSwing, attackPlaying;
    private int previousSwingProgress, swingSequence, playedSwingSequence;
    private String movement;

    public SculkGeoAnimation(T entity, Profile profile) {
        this.entity = entity;
        this.profile = profile;
        this.factory = new AnimationFactory(entity);
    }

    public AnimationFactory getFactory() {
        return factory;
    }

    public void registerControllers(AnimationData data) {
        // These models use the requested native pose solvers. Keeping the old
        // time-based controllers active would overwrite hurt/walk limb input.
        if (profile == Profile.CREEPER || profile == Profile.SKELETON
                || profile == Profile.ENDERMAN || profile == Profile.WARDEN || profile == Profile.CREAKING) return;
        data.addAnimationController(new AnimationController<T>(entity, "movement", profile.transition, this::movementPredicate));
        if (profile.attack != null) {
            data.addAnimationController(new AnimationController<T>(entity, "attacking", profile.transition, this::attackingPredicate));
        }
        procedureController = new AnimationController<T>(entity, "procedure", profile.transition, this::procedurePredicate);
        data.addAnimationController(procedureController);
    }

    private PlayState movementPredicate(AnimationEvent<T> event) {
        AnimationController<?> controller = event.getController();
        if (!entity.isEntityAlive() && profile.death != null) {
            // A moving corpse must still finish its death animation.
            playMovement(controller, profile.death, false);
            return PlayState.CONTINUE;
        }
        if (hasProcedure()) {
            movement = null;
            return PlayState.STOP;
        }
        boolean moving = event.isMoving() || Math.abs(event.getLimbSwingAmount()) >= .15F || isMovingSlowly(event)
                || profile == Profile.HUNTER && hasHunterHorizontalMotion();
        String animation = profile == Profile.HUNTER && moving && (entity.isSprinting()
                || "animation.ShadowHunter.run".equals(entity.getAnimation()))
                ? "animation.ShadowHunter.run" : moving ? profile.walk : profile.idle;
        playMovement(controller, animation, true);
        return PlayState.CONTINUE;
    }

    private boolean hasHunterHorizontalMotion() {
        // Ordinary pursuit is visible before a speed/dash procedure is sent.
        // Tracking interpolation may have displacement but no limb/velocity
        // update on this render pass. Do not require that unrelated state to
        // unlock the hunter's original walk clip.
        double dx = entity.posX - entity.prevPosX, dz = entity.posZ - entity.prevPosZ;
        return dx * dx + dz * dz > 1.0E-6D
                || entity.motionX * entity.motionX + entity.motionZ * entity.motionZ > 1.0E-6D;
    }

    private boolean isMovingSlowly(AnimationEvent<T> event) {
        // GeckoLib 4.7 also marks horizontal speed >= 0.015 as moving. Its
        // 1.12 renderer only checks limb amplitude >= 0.15, suppressing the
        // source walk at ordinary slow speeds. Client interpolation can move
        // an entity without a matching velocity packet, so inspect both.
        if (event.getLimbSwingAmount() == 0F) return false;
        double dx = entity.posX - entity.prevPosX, dz = entity.posZ - entity.prevPosZ;
        double minimumSquared = .015D * .015D;
        return dx * dx + dz * dz >= minimumSquared
                || entity.motionX * entity.motionX + entity.motionZ * entity.motionZ >= minimumSquared;
    }

    private void playMovement(AnimationController<?> controller, String animation, boolean loop) {
        if (!animation.equals(movement)) {
            controller.markNeedsReload();
            movement = animation;
        }
        controller.setAnimation(new AnimationBuilder().addAnimation(animation, loop));
    }

    private PlayState attackingPredicate(AnimationEvent<T> event) {
        updateSwing();
        if (!entity.isEntityAlive() || hasProcedure()) {
            playedSwingSequence = swingSequence;
            attackPlaying = false;
            return PlayState.STOP;
        }
        AnimationController<?> controller = event.getController();
        if (playedSwingSequence != swingSequence) {
            playedSwingSequence = swingSequence;
            controller.markNeedsReload();
            controller.setAnimation(new AnimationBuilder().playOnce(profile.attack));
            attackPlaying = true;
        } else if (controller.getAnimationState() == AnimationState.Stopped) {
            attackPlaying = false;
        }
        return attackPlaying ? PlayState.CONTINUE : PlayState.STOP;
    }

    private void updateSwing() {
        // getSwingProgress(partialTicks) wraps at the end of a swing and varies
        // between material/shadow passes. Read the real entity swing instead:
        // one rising edge or restart corresponds to exactly one attack.
        boolean swinging = entity.isSwingInProgress;
        int progress = entity.swingProgressInt;
        if (swinging && (!previousSwing || progress < previousSwingProgress)) {
            swingSequence++;
        }
        previousSwing = swinging;
        previousSwingProgress = progress;
    }

    private boolean hasProcedure() {
        String synced = entity.getAnimation();
        // The hunter's server tick writes run continuously as a locomotion
        // state. Treating it as a one-shot exclusive procedure stopped walk
        // and attacks, then consumed the same state after a single cycle.
        // Its walk/ambient states likewise belong only to movement.
        if (profile == Profile.HUNTER && ("animation.ShadowHunter.run".equals(synced)
                || "animation.ShadowHunter.walk".equals(synced)
                || "animation.ShadowHunter.ambient".equals(synced))) {
            procedure = "empty";
            procedureEpoch = Integer.MIN_VALUE;
            procedureStarted = false;
            procedureFinished = false;
            return false;
        }
        int epoch = entity.getAnimationTick();
        if (!synced.equals(procedure) || epoch != procedureEpoch) {
            procedure = synced;
            procedureEpoch = epoch;
            procedureStarted = false;
            procedureFinished = false;
        } else if (procedureStarted && procedureController != null
                && procedureController.getAnimationState() == AnimationState.Stopped) {
            // Consume this occurrence locally. Rendering must never change the
            // server's synced animation or restart a completed procedure.
            procedureFinished = true;
        }
        return !"empty".equals(procedure) && !procedureFinished;
    }

    private PlayState procedurePredicate(AnimationEvent<T> event) {
        if (!entity.isEntityAlive() || !hasProcedure()) {
            return PlayState.STOP;
        }
        if (!procedureStarted) {
            AnimationController<?> controller = event.getController();
            controller.markNeedsReload();
            // The fuse is the only looping source procedure. The other source
            // procedures use thenPlay, even where movement uses the same clip.
            boolean loop = profile == Profile.CREEPER && "bom".equals(procedure);
            controller.setAnimation(new AnimationBuilder().addAnimation(procedure, loop));
            procedureStarted = true;
        }
        return PlayState.CONTINUE;
    }
}
