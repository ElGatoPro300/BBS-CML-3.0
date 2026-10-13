package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.MeshData;

/**
 * Invokes BBS per-draw RenderLayer hooks (ThreadLocal; see {@link CustomVertexConsumerProvider}).
 */
@Mixin(RenderType.class)
public class RenderLayerMixin
{
    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;drawIndexed(IIII)V"))
    private void bbs$restoreFormTarget(MeshData buffer, CallbackInfo info)
    {
        FormUtilsClient.getProvider().restoreDrawTarget();
    }
    @Inject(method = "draw", at = @At("HEAD"))
    public void onDraw(MeshData buffer, CallbackInfo info)
    {
        CustomVertexConsumerProvider.drawLayer((RenderType) (Object) this);
        ModelOutlineRenderer.get().captureLayer(buffer);
    }
}
