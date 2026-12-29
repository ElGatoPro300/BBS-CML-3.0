package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.utils.iris.IrisShaderBridge;

import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.samplers.ProgramSamplers;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Registers BBS custom draw-scoped samplers ({@code bbsBodyMask}, {@code bbsMaskTexture}, {@code bbsMask})
 * with Iris 1.12's {@link ProgramSamplers} so shader pack programs bind them natively.
 */
@Mixin(ProgramSamplers.class)
public abstract class IrisProgramSamplersMixin
{
    @Shadow(remap = false)
    public abstract boolean hasSampler(String name);

    @Shadow(remap = false)
    public abstract boolean addDrawTextureSampler(SamplerHolder.TextureBinding binding, boolean internal, String... names);

    @Inject(method = "finish", at = @At("HEAD"), remap = false)
    private void bbs$registerCustomSamplers(CallbackInfo info)
    {
        this.bbs$registerSampler("bbsBodyMask");
        this.bbs$registerSampler("bbsMaskTexture");
        this.bbs$registerSampler("bbsMask");
        this.bbs$registerSampler(HoleSourcePatch.SAMPLER);
    }

    private void bbs$registerSampler(String name)
    {
        if (this.hasSampler(name))
        {
            GlSampler irisSampler = "bbsMaskTexture".equals(name) ? GlSampler.LINEAR : GlSampler.NEAREST;
            SamplerHolder.TextureBinding binding = new SamplerHolder.TextureBinding(
                name,
                () -> IrisShaderBridge.resolveBbsSamplerView(name),
                () -> irisSampler,
                () -> IrisShaderBridge.resolveBbsNativeSampler(name)
            );

            this.addDrawTextureSampler(binding, true, name);
        }
    }
}
