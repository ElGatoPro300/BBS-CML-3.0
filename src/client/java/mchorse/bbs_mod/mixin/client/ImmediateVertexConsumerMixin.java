package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.MeshData;

/** Covers both explicit draws and automatic flushes when a form changes render layers. */
@Mixin(MultiBufferSource.BufferSource.class)
public class ImmediateVertexConsumerMixin
{
    @WrapOperation(method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderType;draw(Lcom/mojang/blaze3d/vertex/MeshData;)V"))
    private void bbs$drawFormLayer(RenderType layer, MeshData buffer, Operation<Void> original)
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
