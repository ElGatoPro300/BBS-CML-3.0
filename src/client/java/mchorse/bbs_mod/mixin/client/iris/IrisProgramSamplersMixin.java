package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisExternalResources;

import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.samplers.ProgramSamplers;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(ProgramSamplers.class)
public abstract class IrisProgramSamplersMixin
{
    @Shadow(remap = false)
    private Map<String, ShaderResourceLayout.Descriptor> declarations;

    @Shadow(remap = false)
    private Map<String, ?> samplers;

    @Shadow(remap = false)
    private Map<String, ?> images;

    @Shadow(remap = false)
    private SamplerHolder.TextureBinding fallback;

    @Inject(method = "finish", at = @At("HEAD"), remap = false)
    private void bbs$pruneExternalDeclarations(CallbackInfo info)
    {
        IrisExternalResources.pruneExternalDeclarations(this.declarations, this.samplers, this.images, this.fallback != null);
    }
}
