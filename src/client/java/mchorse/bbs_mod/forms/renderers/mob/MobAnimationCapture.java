package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;

import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Reads and writes the animation state of the entity a mob form draws, for the Trail copies. The state holds what the
 * mob showed in a frame (the partial tick already applied); the copy is drawn with a partial tick of its own, so
 * writing the state puts the entity where that partial tick leaves the same values, and the delta is applied once.
 */
public final class MobAnimationCapture
{
    private MobAnimationCapture()
    {}

    /** @param delta the partial tick the entity is being drawn with */
    public static MobAnimationState capture(LivingEntity entity, float delta)
    {
        return capture(entity, delta, EntityAngleOffsets.NONE);
    }

    /** @param offsets what the film modifiers added to the angles of the film entity in this draw */
    public static MobAnimationState capture(LivingEntity entity, float delta, EntityAngleOffsets offsets)
    {
        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) entity.limbAnimator;

        return new MobAnimationState(
            limbs.getPos() - limbs.getSpeed() * (1F - delta),
            MathHelper.lerp(delta, limbs.getPrevSpeed(), limbs.getSpeed()),
            entity.getHandSwingProgress(delta),
            entity.age + delta,
            MathHelper.lerpAngleDegrees(delta, entity.lastHeadYaw, entity.getHeadYaw()),
            MathHelper.lerp(delta, entity.lastPitch, entity.getPitch()),
            entity.isSneaking(),
            entity.getPose().ordinal(),
            offsets
        );
    }

    /**
     * Puts the state on the entity so that drawing it with {@link MobAnimationState#delta()} shows the state.
     *
     * @return what puts the entity back as it was
     */
    public static Runnable apply(LivingEntity entity, MobAnimationState state)
    {
        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) entity.limbAnimator;
        float pos = limbs.getPos();
        float speed = limbs.getSpeed();
        float prevSpeed = limbs.getPrevSpeed();
        float swing = entity.handSwingProgress;
        float lastSwing = entity.lastHandSwingProgress;
        int age = entity.age;
        float headYaw = entity.getHeadYaw();
        float prevHeadYaw = entity.lastHeadYaw;
        float pitch = entity.getPitch();
        float prevPitch = entity.lastPitch;
        boolean sneaking = entity.isSneaking();
        EntityPose pose = entity.getPose();
        EntityPose[] poses = EntityPose.values();
        float delta = state.delta();

        /* The limb position is read as pos - speed * (1 - delta), and the speed and the rest as a lerp from the previous value */
        limbs.setSpeed(state.limbSpeed());
        limbs.setPrevSpeed(state.limbSpeed());
        limbs.setPos(state.limbPos() + state.limbSpeed() * (1F - delta));
        entity.handSwingProgress = state.handSwing();
        entity.lastHandSwingProgress = state.handSwing();
        entity.age = state.wholeAge();
        entity.setHeadYaw(state.headYaw());
        entity.lastHeadYaw = state.headYaw();
        entity.setPitch(state.pitch());
        entity.lastPitch = state.pitch();
        entity.setSneaking(state.sneaking());
        entity.setPose(poses[Math.max(0, Math.min(poses.length - 1, state.pose()))]);

        return () ->
        {
            limbs.setPos(pos);
            limbs.setSpeed(speed);
            limbs.setPrevSpeed(prevSpeed);
            entity.handSwingProgress = swing;
            entity.lastHandSwingProgress = lastSwing;
            entity.age = age;
            entity.setHeadYaw(headYaw);
            entity.lastHeadYaw = prevHeadYaw;
            entity.setPitch(pitch);
            entity.lastPitch = prevPitch;
            entity.setSneaking(sneaking);
            entity.setPose(pose);
        };
    }
}
