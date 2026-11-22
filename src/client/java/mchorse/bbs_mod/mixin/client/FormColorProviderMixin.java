package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.systems.VertexSorter;

/** The provider owns the effect scope, including flushes triggered by a layer switch. */
@Mixin(VertexConsumerProvider.Immediate.class)
public class FormColorProviderMixin
{
    @WrapOperation(method = "draw(Lnet/minecraft/client/render/RenderLayer;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/RenderLayer;draw(Lnet/minecraft/client/render/BufferBuilder;Lcom/mojang/blaze3d/systems/VertexSorter;)V"))
    private void bbs$drawColorLayer(RenderLayer layer, BufferBuilder buffer, VertexSorter sorter, Operation<Void> original)
    {
        if ((Object) this instanceof CustomVertexConsumerProvider provider)
        {
            if (!buffer.isBuilding())
            {
                return;
            }

            if (layer.hasCrumbling())
            {
                buffer.setSorter(sorter);
            }

            BufferBuilder.BuiltBuffer built = buffer.endNullable();

            if (built != null)
            {
                if (provider.drawColorLayer(layer, built))
                {
                    return;
                }

                layer.startDrawing();
                try
                {
                    BufferRenderer.drawWithGlobalProgram(built);
                }
                finally
                {
                    layer.endDrawing();
                }
            }

            return;
        }

        original.call(layer, buffer, sorter);
    }
}
