package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.cubic.animation.AnimatedPlayerState;
import mchorse.bbs_mod.cubic.animation.PlayerItemPose;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Limits recorded item poses to BBS procedural states or the scoped mob draw. */
@Mixin(HumanoidModel.class)
public class BipedEntityModelMixin
{
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("HEAD"))
    private void preparePlayerItemPose(HumanoidRenderState state, CallbackInfo info)
    {
        IEntity target = ((AnimatedPlayerState) state).bbs$getTarget();
        if (target != null)
        {
            HumanoidModel.ArmPose[] poses = PlayerItemPose.getArmPoses(target);

            state.rightArmPose = poses[0];
            state.leftArmPose = poses[1];
        }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void applyPlayerItemPose(HumanoidRenderState state, CallbackInfo info)
    {
        IEntity target = ((AnimatedPlayerState) state).bbs$getTarget();
        if (target != null)
        {
            PlayerItemPose.applyConsumption((HumanoidModel<?>) (Object) this, target, ((AnimatedPlayerState) state).bbs$getTransition());
        }
    }
}
