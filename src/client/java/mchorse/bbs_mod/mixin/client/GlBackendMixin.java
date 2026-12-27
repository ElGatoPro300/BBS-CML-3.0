package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.PipelineVariants;

import net.minecraft.client.gl.CompiledShaderPipeline;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderSourceGetter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/** A variant of a pipeline that only changes its state runs the very program of that pipeline, so the uniforms put in one are in the other. */
@Mixin(GlBackend.class)
public abstract class GlBackendMixin
{
    @Shadow
    public abstract CompiledShaderPipeline precompilePipeline(RenderPipeline pipeline, ShaderSourceGetter sources);

    @Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
    private void bbs$shareProgram(RenderPipeline pipeline, ShaderSourceGetter sources, CallbackInfoReturnable<ShaderProgram> info)
    {
        RenderPipeline contract = PipelineVariants.contractOf(pipeline);

        if (contract != pipeline)
        {
            info.setReturnValue(this.precompilePipeline(contract, sources).program());
        }
    }
}
