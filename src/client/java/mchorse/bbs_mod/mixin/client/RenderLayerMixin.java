package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;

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
    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;drawIndexed(IIII)V"))
    private void bbs$restoreFormTarget(BuiltBuffer buffer, CallbackInfo info)
    {
        FormUtilsClient.getProvider().restoreDrawTarget();
    }
    @Inject(method = "draw", at = @At("HEAD"))
    public void onDraw(BuiltBuffer buffer, CallbackInfo info)
    {
        CustomVertexConsumerProvider.drawLayer((RenderLayer) (Object) this);
        ModelOutlineRenderer.get().captureLayer(buffer);
    }
}
