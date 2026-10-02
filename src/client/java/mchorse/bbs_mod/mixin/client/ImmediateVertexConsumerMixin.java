package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Covers both explicit draws and automatic flushes when a form changes render layers. */
@Mixin(VertexConsumerProvider.Immediate.class)
public class ImmediateVertexConsumerMixin
{
    @WrapOperation(method = "draw(Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/BufferBuilder;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/RenderLayer;draw(Lnet/minecraft/client/render/BuiltBuffer;)V"))
    private void bbs$drawFormLayer(RenderLayer layer, BuiltBuffer buffer, Operation<Void> original)
    {
        if ((Object) this instanceof CustomVertexConsumerProvider provider)
        {
            provider.drawBuffer(layer, buffer);
        }
        else
        {
            original.call(layer, buffer);
        }
    }
}
