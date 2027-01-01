package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobAnimationClock;
import mchorse.bbs_mod.forms.renderers.mob.MobFeatureModels;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin
{
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void bbs$renderFeature(RenderLayer feature, PoseStack matrices, MultiBufferSource consumers, int light, Entity entity, float limbAngle, float limbDistance, float transition, float age, float headYaw, float headPitch, Operation<Void> original)
    {
        if (!MobPoseRenderContext.isActive())
        {
            original.call(feature, matrices, consumers, light, entity, limbAngle, limbDistance, transition, age, headYaw, headPitch);
            return;
        }

        MobPoseRenderContext.beginFeatures(((MobFeatureModels) feature).bbs$getModels());

        try
        {
            original.call(feature, matrices, consumers, light, entity, limbAngle, limbDistance, transition, age, headYaw, headPitch);
        }
        finally
        {
            MobPoseRenderContext.endFeatures();
        }
    }

    /** A mob form of a replay animates on the clock of its replay, which can run at another speed. */
    @ModifyReturnValue(method = "getBob", at = @At("RETURN"))
    private float bbs$animationClock(float progress, LivingEntity entity, float transition)
    {
        return MobAnimationClock.apply(entity, progress);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", ordinal = 0, shift = At.Shift.AFTER))
    private void bbs$applyMobPose(LivingEntity livingEntity, float yaw, float transition, PoseStack matrices, MultiBufferSource consumers, int light, CallbackInfo info)
    {
        MobPoseRenderContext.apply();
    }
}
