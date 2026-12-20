package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Evaluates vanilla limb poses once, then maps them onto either supported rig. */
public final class VanillaPlayerAnimator extends ProceduralAnimator
{
    /** The yaw and the roll, in radians, that vanilla leaves on the legs of a player that is standing (0.005) and a little more for the float error. */
    private static final float LEG_NUDGE = 0.0051F;

    private final BipedEntityModel<PlayerAnimationEntity> biped = new BipedEntityModel<>(BipedEntityModel.getModelData(Dilation.NONE, 0F).getRoot().createPart(64, 64));
    private PlayerAnimationEntity entity;

    @Override
    public void applyActions(IEntity target, IModelInstance armature, float transition)
    {
        if (target == null || target.getWorld() == null)
        {
            return;
        }

        if (this.entity == null || this.entity.getWorld() != target.getWorld())
        {
            this.entity = new PlayerAnimationEntity(target);
        }

        this.entity.prepare(target);
        IModel model = armature.getModel();
        PlayerAnimationState state = target.getPlayerAnimationState();

        model.resetPose();

        /* A model with a sneaking pose of its own (the player models carry one that copies vanilla) sneaks with it instead of
         * the vanilla sneak, so both are not added together. A model without one keeps the vanilla sneak */
        Pose sneakingPose = armature.getSneakingPose();
        boolean ownSneak = target.isSneaking() && this.hasPose(sneakingPose);

        if (ownSneak)
        {
            model.applyPose(sneakingPose);
        }

        if (this.basePre != null)
        {
            this.basePre.apply(target, model, transition, 1F, false);
        }

        this.prepareBiped(target, transition, ownSneak);
        boolean legNudge = armature.keepsProceduralLegNudge();

        this.applyPart(model, "head", this.biped.head, legNudge);
        this.applyPart(model, "torso", this.biped.body, legNudge);
        this.applyPart(model, "right_arm", this.biped.rightArm, legNudge);
        this.applyPart(model, "left_arm", this.biped.leftArm, legNudge);
        this.applyPart(model, "right_leg", this.biped.rightLeg, legNudge);
        this.applyPart(model, "left_leg", this.biped.leftLeg, legNudge);
        this.applyRoot(target, model, state, transition);
        this.applyGecko(target, armature, transition);

        if (this.basePost != null)
        {
            this.basePost.postApply(target, model, transition);
        }
    }

    @Override
    public boolean drivesHeadFromYaw()
    {
        return true;
    }

    private boolean hasPose(Pose pose)
    {
        for (PoseTransform transform : pose.transforms.values())
        {
            if (!transform.isDefault())
            {
                return true;
            }
        }

        return false;
    }

    private void prepareBiped(IEntity target, float transition, boolean ownSneak)
    {
        /* Vanilla leaves some pivots untouched in individual poses. Start each
         * evaluation from the model's own neutral pivots, including after seeking. */
        this.biped.head.resetTransform();
        this.biped.body.resetTransform();
        this.biped.rightArm.resetTransform();
        this.biped.leftArm.resetTransform();
        this.biped.rightLeg.resetTransform();
        this.biped.leftLeg.resetTransform();

        PlayerAnimationState state = target.getPlayerAnimationState();
        this.biped.sneaking = this.entity.isSneaking() && !ownSneak;
        this.biped.riding = state.has(PlayerAnimationState.RIDING);
        this.biped.handSwingProgress = target.getHandSwingProgress(transition);
        this.biped.leaningPitch = target.getLeaningPitch(transition);
        float headYaw = MathHelper.lerpAngleDegrees(transition, target.getPrevHeadYaw(), target.getHeadYaw());
        float bodyYaw = MathHelper.lerpAngleDegrees(transition, target.getPrevBodyYaw(), target.getBodyYaw());
        float pitch = MathHelper.lerp(transition, target.getPrevPitch(), target.getPitch());
        boolean sleeping = state.isSleeping();

        this.entity.setTransition(transition);
        this.biped.setAngles(this.entity, sleeping ? 0F : target.getLimbPos(transition), sleeping ? 0F : target.getLimbSpeed(transition),
            target.getAnimationAge(transition), sleeping ? 0F : headYaw - bodyYaw, sleeping ? 0F : pitch);
        this.entity.setTransition(Float.NaN);
    }

    private void applyPart(IModel model, String name, ModelPart part, boolean legNudge)
    {
        RigBone bone = model.getBone(name);

        if (bone == null)
        {
            return;
        }

        Transform transform = bone.getBoneTransform();
        boolean flipped = model.isFacingFlipped();
        float factor = bone.isRotationInDegrees() ? (float) (180D / Math.PI) : 1F;
        float units = bone.isRotationInDegrees() ? 1F : 1F / 16F;

        float yaw = part.yaw;
        float roll = part.roll;

        /* Vanilla gives the legs of a standing player a yaw and a roll of 0.005 (a nudge of its own rig, to stop its legs from fighting over the same pixels): on the rig of a model it shows as the legs
         * a little apart, so it is left out unless the model asks for it (procedural_leg_nudge). A pose that really turns them (riding, with 0.31 and 0.08) is far from it */
        if (!legNudge && name.endsWith("_leg") && Math.abs(yaw) <= LEG_NUDGE && Math.abs(roll) <= LEG_NUDGE)
        {
            yaw = 0F;
            roll = 0F;
        }

        transform.rotate.add((flipped ? part.pitch : -part.pitch) * factor, -yaw * factor, (flipped ? -roll : roll) * factor);
        ModelTransform rest = part.getDefaultTransform();

        /* Transfer only animation displacement; the destination rig retains its
         * own rest offsets instead of inheriting the vanilla player's dimensions. */
        transform.translate.add(-(part.pivotX - rest.pivotX) * units,
            -(part.pivotY - rest.pivotY) * units, (part.pivotZ - rest.pivotZ) * units);
    }

    private void applyRoot(IEntity target, IModel model, PlayerAnimationState state, float transition)
    {
        RigBone root = model.getBone("anchor");

        if (root == null)
        {
            return;
        }

        Transform transform = root.getBoneTransform();
        float pitch = MathHelper.lerp(transition, target.getPrevPitch(), target.getPitch());
        float degrees = root.fromDegrees();
        float units = root.isRotationInDegrees() ? 1F : 1F / 16F;

        if (state.isDead())
        {
            /* World actors already receive this rotation in ActorEntityRenderer. */
            if (!(target instanceof MCEntity entity && entity.getMcEntity() instanceof ActorEntity actor && actor.deathTime > 0))
            {
                transform.rotate.z += Math.min(1F, MathHelper.sqrt(Math.max(0F, (state.deathTicks() + transition - 1F) / 20F * 1.6F))) * 90F * degrees;
            }
        }
        else if (state.isSleeping())
        {
            /* Sleeping entity coordinates already sit above the bed. Rotate face-up,
             * remove the rig's standing pivot height and keep the head at that origin. */
            float pivotHeight = root.getRestTranslation().y;
            float bodyYaw = MathHelper.lerpAngleDegrees(transition, target.getPrevBodyYaw(), target.getBodyYaw());
            float yaw = state.sleepYaw() + bodyYaw + 180F;
            float headOffset = 28F * units - pivotHeight;

            transform.rotate.x += 90F * degrees;
            transform.rotate.y += yaw * degrees;
            transform.translate.y += 3F * units - pivotHeight;
            transform.translate.x += MathHelper.sin(yaw * MathHelper.RADIANS_PER_DEGREE) * headOffset;
            transform.translate.z -= MathHelper.cos(yaw * MathHelper.RADIANS_PER_DEGREE) * headOffset;
        }
        else if (state.has(PlayerAnimationState.RIPTIDE))
        {
            transform.rotate.x += (-90F - pitch) * degrees;
            transform.rotate.y += target.getAnimationAge(transition) * -75F * degrees;
        }
        else if (state.isFlying())
        {
            float ticks = state.flightTicks() + transition;

            transform.rotate.x += MathHelper.clamp(ticks * ticks / 100F, 0F, 1F) * (-90F - pitch) * degrees;
            Vec3d look = target.getRotationVec(transition);
            Vec3d velocity = target.lerpVelocity(transition);
            double length = look.horizontalLengthSquared() * velocity.horizontalLengthSquared();

            if (length > 0D)
            {
                double dot = (velocity.x * look.x + velocity.z * look.z) / Math.sqrt(length);
                double cross = velocity.x * look.z - velocity.z * look.x;

                transform.rotate.y += (float) Math.toDegrees(Math.signum(cross) * Math.acos(MathHelper.clamp(dot, -1D, 1D))) * degrees;
            }
        }
        else if (target.getLeaningPitch(transition) > 0F)
        {
            transform.rotate.x += target.getLeaningPitch(transition) * (target.isTouchingWater() ? -90F - pitch : -90F) * degrees;

            if (state.isSwimming())
            {
                transform.translate.add(0F, -8F * units, 4.8F * units);
            }
        }
    }
}
