package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;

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

        CutQuads cuts = CutQuads.take((RenderLayer) (Object) this);

        /* The glint redraws are not part of the silhouette: their layers hold the glint of the form, not its geometry */
        if (!GlintContext.isActive())
        {
            ModelOutlineRenderer.get().captureLayer(builtBuffer, cuts, HoleBatch.holesOf((RenderLayer) (Object) this));
        }

        HoleBatch.begin((RenderLayer) (Object) this, builtBuffer.getParameters().format(), CustomVertexConsumerProvider.getHijack() != null);
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private void bbs$afterDraw(BufferBuilder buffer, VertexSorter sorter, CallbackInfo info)
    {
        HoleBatch.end();
    }
}
