package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.hud.HudRenderScope;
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

import com.mojang.blaze3d.vertex.MeshData;

/**
 * Invokes BBS per-draw RenderType hooks (ThreadLocal; see {@link CustomVertexConsumerProvider}).
 */
@Mixin(RenderType.class)
public class RenderLayerMixin
{
    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderType;setupRenderState()V", ordinal = 0, shift = At.Shift.AFTER))
    public void onDraw(MeshData buffer, CallbackInfo info)
    {
        HudRenderScope.rebindSurface();
        CustomVertexConsumerProvider.drawLayer((RenderType) (Object) this);

        CutQuads cuts = CutQuads.take((RenderType) (Object) this);

        /* The glint redraws are not part of the silhouette: their layers hold the glint of the form, not its geometry */
        if (!GlintContext.isActive())
        {
            ModelOutlineRenderer.get().captureLayer(new BuiltMesh(buffer), cuts, HoleBatch.holesOf((RenderType) (Object) this));
        }

        HoleBatch.begin((RenderType) (Object) this, buffer.drawState().format(), CustomVertexConsumerProvider.getHijack() != null);
    }

    @Inject(method = "draw(Lcom/mojang/blaze3d/vertex/MeshData;)V", at = @At("RETURN"))
    private void bbs$afterDraw(MeshData buffer, CallbackInfo info)
    {
        HoleBatch.end();
    }

    @Inject(method = "draw", at = @At("RETURN"))
    private void restoreHudSurface(MeshData buffer, CallbackInfo info)
    {
        HudRenderScope.rebindSurface();
    }
}
