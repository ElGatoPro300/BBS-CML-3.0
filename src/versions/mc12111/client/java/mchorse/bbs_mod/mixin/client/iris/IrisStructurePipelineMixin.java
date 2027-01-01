package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.forms.structure.BakedStructure;

import net.irisshaders.iris.pipeline.PipelineManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rebuilds structure shading when Iris changes its ambient occlusion encoding. */
@Mixin(value = PipelineManager.class, remap = false)
public class IrisStructurePipelineMixin
{
    @Inject(method = "destroyPipeline", at = @At("HEAD"))
    private void bbs$invalidateStructureShading(CallbackInfo ci)
    {
        BakedStructure.invalidateAll();
    }
}
