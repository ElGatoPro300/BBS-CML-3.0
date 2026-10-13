package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.util.Mth;

/** Adapts recorded limb inputs to the 1.21.4 vanilla biped state contract. */
public final class PlayerAnimationRenderState extends BipedEntityRenderState
{
    public IEntity target;
    public float transition;

    public void prepare(PlayerAnimationEntity entity, IEntity target, float transition)
    {
        HumanoidMobRenderer.extractHumanoidRenderState(entity, this, transition, Minecraft.getInstance().getItemModelResolver());
        this.target = target;
        this.transition = transition;
        this.age = target.getAge() + transition;
        this.pose = target.getEntityPose();
        this.isInSneakingPose = entity.isShiftKeyDown();
        this.baby = false;
        this.baseScale = 1F;
        this.ageScale = 1F;
        boolean sleeping = target.getPlayerAnimationState().isSleeping();
        this.limbSwingAnimationProgress = sleeping ? 0F : target.getLimbPos(transition);
        this.limbSwingAmplitude = sleeping ? 0F : target.getLimbSpeed(transition);
        this.relativeHeadYaw = sleeping ? 0F : Mth.rotLerp(transition, target.getPrevHeadYaw(), target.getHeadYaw())
            - Mth.rotLerp(transition, target.getPrevBodyYaw(), target.getBodyYaw());
        this.pitch = sleeping ? 0F : Mth.lerp(transition, target.getPrevPitch(), target.getPitch());
    }
}
