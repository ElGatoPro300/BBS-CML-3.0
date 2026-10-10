package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobSkeleton;

import net.minecraft.client.model.Model;
import net.minecraft.client.render.OutlineVertexConsumerProvider;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.entity.model.EntityModel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import java.util.IdentityHashMap;
import java.util.Map;

/** Applies scoped poses after the deferred command has evaluated vanilla animation. */
@Mixin(ModelCommandRenderer.class)
public class ModelCommandRendererMixin
{
    @Unique
    private final Map<EntityModel<?>, MobSkeleton> bbs$skeletons = new IdentityHashMap<>();

    @WrapMethod(method = "render(Lnet/minecraft/client/render/command/OrderedRenderCommandQueueImpl$ModelCommand;Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/VertexConsumer;Lnet/minecraft/client/render/OutlineVertexConsumerProvider;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;)V")
    private void bbs$poseCommand(OrderedRenderCommandQueueImpl.ModelCommand<?> command, RenderLayer layer,
        VertexConsumer vertices, OutlineVertexConsumerProvider outlines, VertexConsumerProvider.Immediate effects,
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

    @WrapOperation(method = "render(Lnet/minecraft/client/render/command/OrderedRenderCommandQueueImpl$ModelCommand;Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/VertexConsumer;Lnet/minecraft/client/render/OutlineVertexConsumerProvider;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setAngles(Ljava/lang/Object;)V"))
    private void bbs$poseAfterAnimation(Model<?> model, Object state, Operation<Void> original)
    {
        original.call(model, state);

        if (model instanceof EntityModel<?> entityModel && MobPoseRenderContext.isActive())
        {
            MobPoseRenderContext.apply(this.bbs$skeletons.computeIfAbsent(entityModel, MobSkeleton::new));
        }
    }
}
