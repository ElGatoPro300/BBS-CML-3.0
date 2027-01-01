package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.cubic.animation.AnimatedPlayerState;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationClock;
import mchorse.bbs_mod.forms.renderers.mob.MobFeatureModels;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin
{
    @Unique
    private final Map<EntityModel<?>, MobSkeleton> bbs$skeletons = new IdentityHashMap<>();

    @WrapOperation(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private void bbs$renderFeature(RenderLayer feature, PoseStack matrices, MultiBufferSource consumers, int light, EntityRenderState state, float headYaw, float headPitch, Operation<Void> original)
    {
        if (!MobPoseRenderContext.isActive())
        {
            original.call(feature, matrices, consumers, light, state, headYaw, headPitch);
            return;
        }

        MobPoseRenderContext.beginFeatures(((MobFeatureModels) feature).bbs$getModels());

        try
        {
            original.call(feature, matrices, consumers, light, state, headYaw, headPitch);
        }
        finally
        {
            MobPoseRenderContext.endFeatures();
        }
    }

    /** A mob form of a replay animates on the clock of its replay, which can run at another speed. */
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void bbs$animationClock(LivingEntity entity, LivingEntityRenderState state, float tickDelta, CallbackInfo info)
    {
        state.ageInTicks = MobAnimationClock.apply(entity, state.ageInTicks);

        if (state instanceof AnimatedPlayerState animated)
        {
            PlayerAnimationEntity player = entity instanceof PlayerAnimationEntity own ? own : null;
            IEntity target = player == null ? null : player.getAnimationTarget();

            animated.bbs$setAnimation(target, target == null ? 0F : player.getTransition(state.ageInTicks));
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)V", ordinal = 0, shift = At.Shift.AFTER))
    private void bbs$applyMobPose(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource consumers, int light, CallbackInfo info)
    {
        if (MobPoseRenderContext.isActive())
        {
            EntityModel<?> model = ((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel();
            MobPoseRenderContext.select(this.bbs$skeletons.computeIfAbsent(model, MobSkeleton::new));
            MobPoseRenderContext.apply();
        }
    }
}
