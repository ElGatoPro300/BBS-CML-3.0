package mchorse.bbs_mod.cubic.animation.gecko.services;

import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.animation.gecko.config.GeckoLimbAnimationConfig;
import mchorse.bbs_mod.cubic.animation.gecko.model.GeckoAnimationContext;
import mchorse.bbs_mod.cubic.animation.gecko.model.GeckoAnimationState;
import mchorse.bbs_mod.cubic.animation.gecko.routes.GeckoLimbRole;
import mchorse.bbs_mod.cubic.animation.gecko.utils.GeckoAnimationMath;

import java.util.Map;
import java.util.WeakHashMap;

/** Adds the procedural motions of one bone on top of its pose, whichever rig the bone comes from. */
public final class GeckoLimbService
{
    private static final float TWO_PI = (float) (Math.PI * 2D);

    private final Map<RigBone, WheelState> wheelStates = new WeakHashMap<>();

    /** @param flipped whether the rig faces the other way, which the base pose answers by flipping the sign of the pitch and of the roll */
    public void apply(RigBone bone, boolean flipped, GeckoLimbRole role, GeckoLimbAnimationConfig config, GeckoAnimationContext context, Map<GeckoAnimationState, Float> weights)
    {
        if (context.riding && role != GeckoLimbRole.HEAD)
        {
            return;
        }

        float direction = config.invert ? -1F : 1F;
        float idleWeight = weights.getOrDefault(GeckoAnimationState.IDLE, 0F);
        float attackWeight = weights.getOrDefault(GeckoAnimationState.ATTACK, 0F);
        float moveWeight = Math.max(Math.max(weights.getOrDefault(GeckoAnimationState.WALK, 0F), weights.getOrDefault(GeckoAnimationState.RUN, 0F)),
            weights.getOrDefault(GeckoAnimationState.SWIM, 0F));
        float x = 0F;
        float y = 0F;
        float z = 0F;

        if (config.lookX && role == GeckoLimbRole.HEAD)
        {
            x += (float) Math.toRadians(-context.pitch * direction);
        }

        if (config.lookY)
        {
            y += (float) Math.toRadians(-context.yaw * direction);
        }

        if (config.idle && idleWeight > 0F)
        {
            float armDirection = role == GeckoLimbRole.LEFT_ARM ? -1F : 1F;
            float factor = direction * idleWeight;

            z += GeckoAnimationMath.idleRoll(context.age, armDirection) * factor;
            x += GeckoAnimationMath.idlePitch(context.age, armDirection) * factor;
        }

        if (config.swiping && attackWeight > 0F && context.handSwing > 0F)
        {
            float progress = config.invert ? 1F - context.handSwing : context.handSwing;

            x += GeckoAnimationMath.swipePitch(progress) * direction * attackWeight;
            z += GeckoAnimationMath.swipeRoll(progress) * direction * attackWeight;
        }

        if (config.swinging && moveWeight > 0F && role.isLimb())
        {
            x += GeckoAnimationMath.swingPitch(context.limbPhase, context.limbSpeed, context.movementCoefficient, role.isLeft()) * direction * moveWeight;
        }

        if (config.wheel && (context.preview || weights.getOrDefault(GeckoAnimationState.WHEEL, 0F) > 0F))
        {
            float rotation = this.spin(bone, config, context, direction);

            switch (config.wheelAxis)
            {
                case "y" -> y += rotation;
                case "z" -> z += rotation;
                default -> x += rotation;
            }
        }
        else
        {
            this.wheelStates.remove(bone);
        }

        /* The channel of the bone is in degrees or in radians depending on the rig */
        float factor = bone.isRotationInDegrees() ? (float) (180D / Math.PI) : 1F;
        float side = flipped ? -1F : 1F;

        bone.getBoneTransform().rotate.add(x * factor * side, y * factor, z * factor * side);
    }

    /** The angle in radians a wheel has turned to, which keeps its speed and its direction from frame to frame. */
    private float spin(RigBone bone, GeckoLimbAnimationConfig config, GeckoAnimationContext context, float direction)
    {
        WheelState state = this.wheelStates.computeIfAbsent(bone, key -> new WheelState());

        state.direction = GeckoAnimationMath.wheelDirection(context.forwardSpeed, state.direction);

        float linearSpeed = GeckoAnimationMath.wheelLinearSpeed(context.forwardSpeed, context.horizontalSpeed, state.direction);

        if (context.preview)
        {
            if (Math.abs(linearSpeed) < 0.01F)
            {
                linearSpeed = 1.2F * state.direction;
            }

            linearSpeed *= context.previewWheelSpeed;
        }

        float target = GeckoAnimationMath.wheelTargetAngularSpeed(linearSpeed, config.wheelSpeed) * direction;
        float lerp = context.preview ? 0.45F : GeckoAnimationMath.wheelLerpFactor(context.horizontalSpeed);

        state.angularVelocity = GeckoAnimationMath.wheelRotation(state.angularVelocity, target, lerp);
        state.accumulatedAngle = (state.accumulatedAngle + state.angularVelocity) % TWO_PI;

        return state.accumulatedAngle;
    }

    private static class WheelState
    {
        private float angularVelocity;
        private float accumulatedAngle;
        private float direction = 1F;
    }
}
