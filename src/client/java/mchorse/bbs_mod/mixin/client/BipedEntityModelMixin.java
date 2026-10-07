package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationRenderState;
import mchorse.bbs_mod.cubic.animation.PlayerItemPose;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;

import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Limits recorded item poses to BBS procedural states or the scoped mob draw. */
@Mixin(BipedEntityModel.class)
public class BipedEntityModelMixin
{
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("HEAD"))
    private void preparePlayerItemPose(BipedEntityRenderState state, CallbackInfo info)
    {
        IEntity target = this.bbs$target(state);
        if (target != null)
        {
            PlayerItemPose.prepare(state, target);
        }
    }

    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("TAIL"))
    private void applyPlayerItemPose(BipedEntityRenderState state, CallbackInfo info)
    {
        IEntity target = this.bbs$target(state);
        if (target != null)
        {
            float transition = state instanceof PlayerAnimationRenderState player ? player.transition : MobPoseRenderContext.getTransition();
            PlayerItemPose.applyConsumption((BipedEntityModel<?>) (Object) this, target, transition);
        }
    }

    @Unique
    private IEntity bbs$target(BipedEntityRenderState state)
    {
        return state instanceof PlayerAnimationRenderState player ? player.target : MobPoseRenderContext.getAnimationTarget();
    }
}
