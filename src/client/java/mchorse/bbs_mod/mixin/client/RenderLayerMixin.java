package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.joml.Vector4f;
import org.joml.Vector4fc;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/**
 * Invokes BBS per-draw RenderLayer hooks (ThreadLocal; see {@link CustomVertexConsumerProvider}).
 */
@Mixin(RenderLayer.class)
public class RenderLayerMixin
{
    @ModifyArg(method = "draw", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"), index = 0)
    private RenderPipeline bbs$scopedPipeline(RenderPipeline pipeline)
    {
        return FormUtilsClient.getProvider().resolvePipeline(pipeline);
    }

    @ModifyArg(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/DynamicUniforms;write(Lorg/joml/Matrix4fc;Lorg/joml/Vector4fc;Lorg/joml/Vector3fc;Lorg/joml/Matrix4fc;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"), index = 1)
    private Vector4fc bbs$modulateScopedColor(Vector4fc color)
    {
        float fade = GlintLayers.getFade((RenderLayer) (Object) this);

        return new Vector4f(color).mul(ShaderDrawScope.getColor()).mul(fade, fade, fade, 1F);
    }

    @Inject(method = "draw", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderPass;drawIndexed(IIII)V"))
    private void bbs$restoreFormTarget(BuiltBuffer buffer, CallbackInfo info)
    {
        FormUtilsClient.getProvider().restoreDrawTarget();
        if (FramebufferEmission.inFill())
        {
            RenderLayer layer = (RenderLayer) (Object) this;
            RenderPipeline pipeline = FormUtilsClient.getProvider().resolvePipeline(layer.getRenderPipeline());
            FramebufferEmission.onProgram(BBSShaders.program(pipeline));
        }
    }
    @Inject(method = "draw", at = @At("HEAD"))
    public void onDraw(BuiltBuffer buffer, CallbackInfo info)
    {
        RenderLayer self = (RenderLayer) (Object) this;

        GlintLayers.beginDraw(self);
        CustomVertexConsumerProvider.drawLayer(self);

        CutQuads cuts = CutQuads.take((RenderLayer) (Object) this);

        /* The glint redraws are not part of the silhouette: their layers hold the glint of the form, not its geometry */
        if (!GlintContext.isActive())
        {
            ModelOutlineRenderer.get().captureLayer(buffer, cuts, HoleBatch.holesOf((RenderLayer) (Object) this));
        }

        if (HoleBatch.isWaiting(self))
        {
            RenderPipeline source = self.getRenderPipeline();
            RenderPipeline pipeline = FormUtilsClient.getProvider().resolvePipeline(source);

            HoleBatch.begin(self, HoleBatch.programOf(pipeline), pipeline != source);
        }
    }

    @Inject(method = "draw(Lnet/minecraft/client/render/BuiltBuffer;)V", at = @At("RETURN"))
    private void bbs$afterDraw(BuiltBuffer buffer, CallbackInfo info)
    {
        HoleBatch.end();
    }

    @Inject(method = "draw", at = @At("RETURN"))
    public void onDrawEnd(BuiltBuffer buffer, CallbackInfo info)
    {
        FramebufferEmission.afterDraw();
        GlintLayers.endDraw((RenderLayer) (Object) this);
    }
}
