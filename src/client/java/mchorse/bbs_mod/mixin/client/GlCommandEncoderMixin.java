package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.GlState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.backend.opengl.GlCommandEncoder;
import com.mojang.renderpearl.backend.opengl.GlRenderPass;

/** Applies scoped form culling and glint blend overrides around OpenGL command encoder draws. */
@Mixin(GlCommandEncoder.class)
public class GlCommandEncoderMixin
{
    @Unique
    private int[] bbs$glintBlend;

    @Inject(method = "setupDraw", at = @At("TAIL"))
    private void bbs$applyDoubleSidedForm(CallbackInfo info)
    {
        if (FormUtilsClient.getProvider().isDrawingDoubleSided())
        {
            GlState._disableCull();
        }
    }

    @Inject(
        method = "executeDraw",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/opengl/GlCommandEncoder;setupDraw(Lcom/mojang/renderpearl/backend/opengl/GlRenderPass;)V",
            shift = At.Shift.AFTER
        )
    )
    private void bbs$glintBlendBefore(GlRenderPass renderPass, int baseVertex, int firstIndex, int indexCount, IndexType indexType, int instanceCount, int firstInstance, CallbackInfo info)
    {
        this.bbs$glintBlend = GlintModelPass.beforeDraw();
    }

    @Inject(method = "executeDraw", at = @At("RETURN"))
    private void bbs$glintBlendAfter(GlRenderPass renderPass, int baseVertex, int firstIndex, int indexCount, IndexType indexType, int instanceCount, int firstInstance, CallbackInfo info)
    {
        GlintModelPass.afterDraw(this.bbs$glintBlend);
        this.bbs$glintBlend = null;
    }
}
