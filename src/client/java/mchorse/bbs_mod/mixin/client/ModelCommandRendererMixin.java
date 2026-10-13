package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.IdentityHashMap;
import java.util.Map;

/** Applies scoped poses after the deferred command has evaluated vanilla animation. */
@Mixin(ModelFeatureRenderer.class)
public class ModelCommandRendererMixin
{
    @Unique
    private final Map<EntityModel<?>, MobSkeleton> bbs$skeletons = new IdentityHashMap<>();

    @WrapMethod(method = "renderModel(Lnet/minecraft/client/renderer/SubmitNodeStorage$ModelSubmit;Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/renderer/OutlineBufferSource;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V")
    private void bbs$poseCommand(SubmitNodeStorage.ModelSubmit<?> command, RenderType layer,
        VertexConsumer vertices, OutlineBufferSource outlines, MultiBufferSource.BufferSource effects,
        Operation<Void> original)
    {
        boolean entered = MobPoseRenderContext.isActive() && command.model() instanceof EntityModel<?> model
            && MobPoseRenderContext.beginQueuedModel(this.bbs$skeletons.computeIfAbsent(model, MobSkeleton::new));

        try
        {
            original.call(command, layer, vertices, outlines, effects);
        }
        finally
        {
            if (entered)
            {
                MobPoseRenderContext.exit();
            }
        }
    }

    @WrapOperation(method = "renderModel(Lnet/minecraft/client/renderer/SubmitNodeStorage$ModelSubmit;Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/renderer/OutlineBufferSource;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V"))
    private void bbs$poseAfterAnimation(Model<?> model, Object state, Operation<Void> original)
    {
        original.call(model, state);

        if (model instanceof EntityModel<?> entityModel && MobPoseRenderContext.isActive())
        {
            MobPoseRenderContext.apply(this.bbs$skeletons.computeIfAbsent(entityModel, MobSkeleton::new));
        }
    }
}
