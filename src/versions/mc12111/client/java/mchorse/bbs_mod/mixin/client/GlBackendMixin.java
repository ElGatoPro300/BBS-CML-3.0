package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.PipelineVariants;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderSource;

/** A variant of a pipeline that only changes its state runs the very program of that pipeline, so the uniforms put in one are in the other. */
@Mixin(GlDevice.class)
public abstract class GlBackendMixin
{
    @Shadow
    public abstract GlRenderPipeline precompilePipeline(RenderPipeline pipeline, ShaderSource sources);

    @Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
    private void bbs$shareProgram(RenderPipeline pipeline, ShaderSource sources, CallbackInfoReturnable<GlProgram> info)
    {
        RenderPipeline contract = PipelineVariants.contractOf(pipeline);

        if (contract != pipeline)
        {
            info.setReturnValue(this.precompilePipeline(contract, sources).program());
        }
    }
}
