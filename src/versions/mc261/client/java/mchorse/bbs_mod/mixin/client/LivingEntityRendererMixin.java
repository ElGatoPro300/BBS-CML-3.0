package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobAnimationClock;
import mchorse.bbs_mod.forms.renderers.mob.MobFeatureModels;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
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

    @WrapOperation(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private void bbs$renderFeature(RenderLayer feature, PoseStack matrices, SubmitNodeCollector consumers, int light, EntityRenderState state, float headYaw, float headPitch, Operation<Void> original)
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
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private void bbs$selectMobModel(LivingEntityRenderState state, PoseStack matrices, SubmitNodeCollector consumers, CameraRenderState camera, CallbackInfo info)
    {
        if (MobPoseRenderContext.isActive())
        {
            EntityModel<?> model = ((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel();
            MobPoseRenderContext.selectSkeleton(this.bbs$skeletons.computeIfAbsent(model, MobSkeleton::new));
        }
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V", ordinal = 0, shift = At.Shift.AFTER))
    private void bbs$applyMobPose(LivingEntityRenderState state, PoseStack matrices, SubmitNodeCollector consumers, CameraRenderState camera, CallbackInfo info)
    {
        if (MobPoseRenderContext.isActive())
        {
            EntityModel<?> model = ((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel();
            MobPoseRenderContext.apply(this.bbs$skeletons.computeIfAbsent(model, MobSkeleton::new));
        }
    }
}
