package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import com.mojang.blaze3d.systems.VertexSorter;

/**
 * Invokes BBS per-draw RenderLayer hooks (ThreadLocal; see {@link CustomVertexConsumerProvider}).
 */
@Mixin(RenderLayer.class)
public class RenderLayerMixin
{
    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/RenderLayer;startDrawing()V", ordinal = 0, shift = At.Shift.AFTER), locals = LocalCapture.CAPTURE_FAILHARD)
    public void onDraw(BufferBuilder buffer, VertexSorter sorter, CallbackInfo info, BufferBuilder.BuiltBuffer builtBuffer)
    {
        CustomVertexConsumerProvider.drawLayer((RenderLayer) (Object) this);
        ModelOutlineRenderer.get().captureLayer(builtBuffer);
    }
}
