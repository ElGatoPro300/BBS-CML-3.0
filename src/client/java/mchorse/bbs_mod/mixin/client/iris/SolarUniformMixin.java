package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.client.BBSRendering;

import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.uniforms.FrameUpdateNotifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CommonUniforms.class, remap = false)
public class SolarUniformMixin
{
    @Inject(method = "generalCommonUniforms", at = @At("TAIL"))
    private static void bbs$registerSolarYaw(UniformHolder holder, FrameUpdateNotifier notifier, PackDirectives directives, CallbackInfo info)
    {
        holder.uniform1f(UniformUpdateFrequency.PER_FRAME, "bbsCelestialYaw", BBSRendering::getSunPathRotationDegrees);
    }
}
