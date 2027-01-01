package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.platform.BuiltMesh;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;

/**
 * Invokes BBS per-draw RenderType hooks (ThreadLocal; see {@link CustomVertexConsumerProvider}).
 */
@Mixin(RenderType.class)
public class RenderLayerMixin
{
    @Inject(method = "end", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderType;setupRenderState()V", ordinal = 0, shift = At.Shift.AFTER), locals = LocalCapture.CAPTURE_FAILHARD)
    public void onDraw(BufferBuilder buffer, VertexSorting sorter, CallbackInfo info, BufferBuilder.RenderedBuffer builtBuffer)
    {
        CustomVertexConsumerProvider.drawLayer((RenderType) (Object) this);

        CutQuads cuts = CutQuads.take((RenderType) (Object) this);

        /* The glint redraws are not part of the silhouette: their layers hold the glint of the form, not its geometry */
        if (!GlintContext.isActive())
        {
            ModelOutlineRenderer.get().captureLayer(new BuiltMesh(builtBuffer), cuts, HoleBatch.holesOf((RenderType) (Object) this));
        }

        HoleBatch.begin((RenderType) (Object) this, builtBuffer.drawState().format(), CustomVertexConsumerProvider.getHijack() != null);
    }

    @Inject(method = "end", at = @At("RETURN"))
    private void bbs$afterDraw(BufferBuilder buffer, VertexSorting sorter, CallbackInfo info)
    {
        HoleBatch.end();
    }
}
