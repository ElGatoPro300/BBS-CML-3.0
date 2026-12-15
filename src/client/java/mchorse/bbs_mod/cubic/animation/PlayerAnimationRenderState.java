package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;

/** Adapts recorded limb inputs to the 26.1 vanilla humanoid state contract. */
public final class PlayerAnimationRenderState extends HumanoidRenderState
{
    public IEntity target;
    public float transition;

    public void prepare(PlayerAnimationEntity entity, IEntity target, float transition)
    {
        HumanoidMobRenderer.extractHumanoidRenderState(entity, this, transition, Minecraft.getInstance().getItemModelResolver());
        this.target = target;
        this.transition = transition;
        this.ageInTicks = target.getAnimationAge(transition);
        this.pose = target.getEntityPose();
        this.isCrouching = entity.isShiftKeyDown();
        this.isBaby = false;
        this.scale = 1F;
        this.ageScale = 1F;
        boolean sleeping = target.getPlayerAnimationState().isSleeping();
        this.walkAnimationPos = sleeping ? 0F : target.getLimbPos(transition);
        this.walkAnimationSpeed = sleeping ? 0F : target.getLimbSpeed(transition);
        this.yRot = sleeping ? 0F : Mth.rotLerp(transition, target.getPrevHeadYaw(), target.getHeadYaw())
            - Mth.rotLerp(transition, target.getPrevBodyYaw(), target.getBodyYaw());
        this.xRot = sleeping ? 0F : Mth.lerp(transition, target.getPrevPitch(), target.getPitch());
    }
}
