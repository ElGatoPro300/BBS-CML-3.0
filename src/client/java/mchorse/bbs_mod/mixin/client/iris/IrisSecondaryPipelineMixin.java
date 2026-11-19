package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PipelineManager.class, remap = false)
public class IrisSecondaryPipelineMixin
{
    @Inject(method = "destroyPipeline", at = @At("HEAD"))
    private void bbs$releaseSecondaryPipelines(CallbackInfo ci)
    {
        SecondarySceneRenderer.get().invalidateShaderPipelines();
    }

    @Inject(method = "preparePipeline", at = @At("HEAD"), cancellable = true)
    private void bbs$secondaryPipeline(CallbackInfoReturnable<WorldRenderingPipeline> cir)
    {
        WorldRenderingPipeline pipeline = (WorldRenderingPipeline) SecondarySceneRenderer.get().getActiveShaderPipeline();

        if (pipeline != null)
        {
            ((IrisPipelineManagerAccessor) this).bbs$setPipeline(pipeline);
            cir.setReturnValue(pipeline);
        }
    }
}
