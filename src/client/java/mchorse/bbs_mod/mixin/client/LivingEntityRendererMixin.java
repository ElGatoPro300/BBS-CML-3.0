package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobAnimationClock;
import mchorse.bbs_mod.forms.renderers.mob.MobFeatureModels;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin
{
    @Unique
    private final Map<EntityModel<?>, MobSkeleton> bbs$skeletons = new IdentityHashMap<>();

    @WrapOperation(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/feature/FeatureRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/client/render/entity/state/EntityRenderState;FF)V"))
    private void bbs$renderFeature(FeatureRenderer feature, MatrixStack matrices, VertexConsumerProvider consumers, int light, EntityRenderState state, float headYaw, float headPitch, Operation<Void> original)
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
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void bbs$animationClock(LivingEntity entity, LivingEntityRenderState state, float tickDelta, CallbackInfo info)
    {
        state.age = MobAnimationClock.apply(entity, state.age);
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/model/EntityModel;setAngles(Lnet/minecraft/client/render/entity/state/EntityRenderState;)V", ordinal = 0, shift = At.Shift.AFTER))
    private void bbs$applyMobPose(LivingEntityRenderState state, MatrixStack matrices, VertexConsumerProvider consumers, int light, CallbackInfo info)
    {
        if (MobPoseRenderContext.isActive())
        {
            EntityModel<?> model = ((LivingEntityRenderer<?, ?, ?>) (Object) this).getModel();
            MobPoseRenderContext.apply(this.bbs$skeletons.computeIfAbsent(model, MobSkeleton::new));
        }
    }
}
