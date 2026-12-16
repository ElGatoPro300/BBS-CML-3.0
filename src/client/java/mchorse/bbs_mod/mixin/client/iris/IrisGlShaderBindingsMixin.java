package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisExternalResources;

import net.irisshaders.iris.opengl.GlShaderBindings;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

/**
 * Isolates unmanaged external samplers, UBOs, and SSBOs after Iris assigns managed bindings,
 * preventing unit-0 sampler collisions, UBO slot clobbering, and undefined reads on unbound SSBOs.
 */
@Mixin(value = GlShaderBindings.class, remap = false)
public abstract class IrisGlShaderBindingsMixin
{
    @Shadow
    public int program;

    @Shadow
    private Object2IntMap<String> bindings;

    @Unique
    private IrisExternalResources.UnmanagedBuffers bbs$unmanagedBuffers = IrisExternalResources.UnmanagedBuffers.EMPTY;

    @Inject(method = "assignBindings", at = @At("TAIL"), remap = false)
    private void bbs$configureUnmanagedResources(CallbackInfo info)
    {
        this.bbs$unmanagedBuffers = IrisExternalResources.configureUnmanagedResources(this.program, this.bindings);
    }

    @Inject(method = "bind", at = @At("TAIL"), remap = false)
    private void bbs$bindUnmanagedFallbacks(ProgramSamplers samplers, DrawUniforms uniforms, CallbackInfo info)
    {
        IrisExternalResources.bindZeroFallbacks(this.bbs$unmanagedBuffers);
    }
}
