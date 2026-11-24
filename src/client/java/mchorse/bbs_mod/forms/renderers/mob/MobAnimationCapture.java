package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.component.SwingAnimation;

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
        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) entity.walkAnimation;

        return new MobAnimationState(
            limbs.getPos() - limbs.getSpeed() * (1F - delta),
            Mth.lerp(delta, limbs.getPrevSpeed(), limbs.getSpeed()),
            entity.getSwingAnimation(delta),
            entity.tickCount + delta,
            Mth.rotLerp(delta, entity.yHeadRotO, entity.getYHeadRot()),
            Mth.lerp(delta, entity.xRotO, entity.getXRot()),
            entity.isCrouching(),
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
        LimbAnimatorAccessor limbs = (LimbAnimatorAccessor) entity.walkAnimation;
        float pos = limbs.getPos();
        float speed = limbs.getSpeed();
        float prevSpeed = limbs.getPrevSpeed();
        float swing = entity.swingState.animation;
        float lastSwing = entity.swingState.oldAnimation;
        LivingEntity.SwingDescription swingDesc = entity.swingState.currentSwing;
        int age = entity.tickCount;
        float headYaw = entity.getYHeadRot();
        float prevHeadYaw = entity.yHeadRotO;
        float pitch = entity.getXRot();
        float prevPitch = entity.xRotO;
        boolean sneaking = entity.isCrouching();
        Pose pose = entity.getPose();
        Pose[] poses = Pose.values();
        float delta = state.delta();

        /* The limb position is read as pos - speed * (1 - delta), and the speed and the rest as a lerp from the previous value */
        limbs.setSpeed(state.limbSpeed());
        limbs.setPrevSpeed(state.limbSpeed());
        limbs.setPos(state.limbPos() + state.limbSpeed() * (1F - delta));
        float handSwing = state.handSwing();
        entity.swingState.animation = handSwing;
        entity.swingState.oldAnimation = handSwing;

        if (handSwing > 0F && entity.swingState.currentSwing == null)
        {
            entity.swingState.currentSwing = new LivingEntity.SwingDescription(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, 6);
        }

        entity.tickCount = state.wholeAge();
        entity.setYHeadRot(state.headYaw());
        entity.yHeadRotO = state.headYaw();
        entity.setXRot(state.pitch());
        entity.xRotO = state.pitch();
        entity.setShiftKeyDown(state.sneaking());
        entity.setPose(poses[Math.max(0, Math.min(poses.length - 1, state.pose()))]);

        return () ->
        {
            limbs.setPos(pos);
            limbs.setSpeed(speed);
            limbs.setPrevSpeed(prevSpeed);
            entity.swingState.animation = swing;
            entity.swingState.oldAnimation = lastSwing;
            entity.swingState.currentSwing = swingDesc;
            entity.tickCount = age;
            entity.setYHeadRot(headYaw);
            entity.yHeadRotO = prevHeadYaw;
            entity.setXRot(pitch);
            entity.xRotO = prevPitch;
            entity.setShiftKeyDown(sneaking);
            entity.setPose(pose);
        };
    }
}
