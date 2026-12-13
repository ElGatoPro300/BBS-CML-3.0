package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.util.math.MathHelper;

/** Adapts recorded limb inputs to the 1.21.4 vanilla biped state contract. */
public final class PlayerAnimationRenderState extends BipedEntityRenderState
{
    public IEntity target;
    public float transition;

    public void prepare(PlayerAnimationEntity entity, IEntity target, float transition)
    {
        BipedEntityRenderer.updateBipedRenderState(entity, this, transition, MinecraftClient.getInstance().getItemModelManager());
        this.target = target;
        this.transition = transition;
        this.age = target.getAnimationAge(transition);
        this.pose = target.getEntityPose();
        this.isInSneakingPose = entity.isSneaking();
        this.baby = false;
        this.baseScale = 1F;
        this.ageScale = 1F;
        boolean sleeping = target.getPlayerAnimationState().isSleeping();
        this.limbSwingAnimationProgress = sleeping ? 0F : target.getLimbPos(transition);
        this.limbSwingAmplitude = sleeping ? 0F : target.getLimbSpeed(transition);
        this.relativeHeadYaw = sleeping ? 0F : MathHelper.lerpAngleDegrees(transition, target.getPrevHeadYaw(), target.getHeadYaw())
            - MathHelper.lerpAngleDegrees(transition, target.getPrevBodyYaw(), target.getBodyYaw());
        this.pitch = sleeping ? 0F : MathHelper.lerp(transition, target.getPrevPitch(), target.getPitch());
    }
}
