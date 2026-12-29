package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Invokes BBS per-draw RenderLayer hooks (ThreadLocal; see {@link CustomVertexConsumerProvider}).
 */
@Mixin(RenderLayer.class)
public class RenderLayerMixin
{
    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/RenderLayer;startDrawing()V", ordinal = 0, shift = At.Shift.AFTER))
    public void onDraw(BuiltBuffer buffer, CallbackInfo info)
    {
        HudRenderScope.rebindSurface();
        CustomVertexConsumerProvider.drawLayer((RenderLayer) (Object) this);

        CutQuads cuts = CutQuads.take((RenderLayer) (Object) this);

        /* The glint redraws are not part of the silhouette: their layers hold the glint of the form, not its geometry */
        if (!GlintContext.isActive())
        {
            ModelOutlineRenderer.get().captureLayer(buffer, cuts, HoleBatch.holesOf((RenderLayer) (Object) this));
        }

        HoleBatch.begin((RenderLayer) (Object) this, buffer.getDrawParameters().format(), CustomVertexConsumerProvider.getHijack() != null);
    }

    @Inject(method = "draw(Lnet/minecraft/client/render/BuiltBuffer;)V", at = @At("RETURN"))
    private void bbs$afterDraw(BuiltBuffer buffer, CallbackInfo info)
    {
        HoleBatch.end();
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private void restoreHudSurface(BuiltBuffer buffer, CallbackInfo info)
    {
        HudRenderScope.rebindSurface();
    }
}
