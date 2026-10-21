package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;

import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;

/** Reads and writes the animation state of the entity a mob form draws, for the Trail copies. */
public final class MobAnimationCapture
{
    private MobAnimationCapture()
    {}

    public static MobAnimationState capture(LivingEntity entity)
    {
        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) entity.limbAnimator;

        return new MobAnimationState(
            limbs.getPos(),
            limbs.getSpeed(),
            limbs.getPrevSpeed(),
            entity.handSwingProgress,
            entity.lastHandSwingProgress,
            entity.age,
            entity.getHeadYaw(),
            entity.prevHeadYaw,
            entity.getPitch(),
            entity.prevPitch,
            entity.isSneaking(),
            entity.getPose().ordinal()
        );
    }

    /**
     * Puts the state on the entity.
     *
     * @return what puts the entity back as it was
     */
    public static Runnable apply(LivingEntity entity, MobAnimationState state)
    {
        MobAnimationState previous = capture(entity);

        write(entity, state);

        return () -> write(entity, previous);
    }

    private static void write(LivingEntity entity, MobAnimationState state)
    {
        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) entity.limbAnimator;
        EntityPose[] poses = EntityPose.values();

        limbs.setPos(state.limbPos());
        limbs.setSpeed(state.limbSpeed());
        limbs.setPrevSpeed(state.limbPrevSpeed());
        entity.handSwingProgress = state.handSwing();
        entity.lastHandSwingProgress = state.lastHandSwing();
        entity.age = Math.round(state.age());
        entity.setHeadYaw(state.headYaw());
        entity.prevHeadYaw = state.prevHeadYaw();
        entity.setPitch(state.pitch());
        entity.prevPitch = state.prevPitch();
        entity.setSneaking(state.sneaking());
        entity.setPose(poses[Math.max(0, Math.min(poses.length - 1, state.pose()))]);
    }
}
