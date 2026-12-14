package mchorse.bbs_mod.cubic.animation.gecko.controllers;

import mchorse.bbs_mod.cubic.animation.gecko.model.GeckoAnimationContext;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.entity.EntityPose;
import net.minecraft.util.math.Vec3d;

/** Reads the motion of an entity into the plain numbers the Gecko rules work with. */
public final class GeckoContextFactory
{
    private static final float TICKS_PER_SECOND = 20F;

    private GeckoContextFactory()
    {}

    public static GeckoAnimationContext create(IEntity target, float transition, float previewWheelSpeed)
    {
        GeckoAnimationContext context = new GeckoAnimationContext();
        float bodyYaw = (float) Lerps.lerpYaw(target.getPrevBodyYaw(), target.getBodyYaw(), transition);
        float headYaw = (float) Lerps.lerpYaw(target.getPrevHeadYaw(), target.getHeadYaw(), transition);
        Vec3d velocity = target.getVelocity();
        double dx = target.getX() - target.getPrevX();
        double dz = target.getZ() - target.getPrevZ();
        float velocitySpeed = (float) Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z) * TICKS_PER_SECOND;
        float displacementSpeed = (float) Math.sqrt(dx * dx + dz * dz) * TICKS_PER_SECOND;
        float bodyYawRad = MathUtils.toRad(bodyYaw);
        float forwardX = -(float) Math.sin(bodyYawRad);
        float forwardZ = (float) Math.cos(bodyYawRad);
        float velocityForward = ((float) velocity.x * forwardX + (float) velocity.z * forwardZ) * TICKS_PER_SECOND;
        float displacementForward = ((float) dx * forwardX + (float) dz * forwardZ) * TICKS_PER_SECOND;

        /* A film moves its actors by position alone: the velocity it keeps can say walking while the limbs still stand, or linger after the position stopped */
        boolean filmDriven = target instanceof StubEntity || target instanceof MCEntity entity && entity.getMcEntity() instanceof ActorEntity;

        context.age = target.getAnimationAge(transition);
        context.handSwing = target.getHandSwingProgress(transition);
        context.yaw = headYaw - bodyYaw;
        context.pitch = (float) Lerps.lerp(target.getPrevPitch(), target.getPitch(), transition);
        context.limbSpeed = target.getLimbSpeed(transition);
        context.limbPhase = target.getLimbPos(transition);
        context.horizontalSpeed = filmDriven ? displacementSpeed : Math.max(velocitySpeed, displacementSpeed);
        context.forwardSpeed = filmDriven || Math.abs(displacementForward) > Math.abs(velocityForward) ? displacementForward : velocityForward;
        context.verticalSpeed = (float) velocity.y * TICKS_PER_SECOND;
        context.onGround = target.isOnGround();
        context.riding = target.isRiding() || target.isSitting();
        context.sprinting = target.isSprinting();
        context.swimming = target.getEntityPose() == EntityPose.SWIMMING;
        context.fallFlying = target.isFallFlying();
        context.usingRiptide = target.isUsingRiptide();
        context.preview = target instanceof StubEntity;
        context.previewWheelSpeed = previewWheelSpeed;

        if (context.riding)
        {
            context.limbSpeed = 0F;
            context.horizontalSpeed = 0F;
            context.forwardSpeed = 0F;
        }
        else
        {
            fillLimbs(context);
        }

        return context;
    }

    /** Gives the swing a speed when the entity moves but its limb animator has not caught up yet, so that the first steps of a film do not stand still. */
    private static void fillLimbs(GeckoAnimationContext context)
    {
        if (context.horizontalSpeed <= 0.08F)
        {
            return;
        }

        float synthesized = MathUtils.clamp(context.horizontalSpeed / 4F, 0F, 1F) * 0.4F;

        if (context.limbSpeed < 0.01F)
        {
            context.limbSpeed = synthesized;
            context.limbPhase += synthesized;
        }
        else if (context.limbPhase == 0F)
        {
            context.limbSpeed = Math.max(context.limbSpeed, synthesized);
            context.limbPhase += Math.max(context.limbSpeed, 0.01F);
        }
    }
}
