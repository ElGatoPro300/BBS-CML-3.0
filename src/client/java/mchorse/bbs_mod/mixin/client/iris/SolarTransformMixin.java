package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisSolarAdapter;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(value = TransformPatcher.class, remap = false)
public class SolarTransformMixin
{
    @Inject(method = "transform", at = @At("RETURN"), cancellable = true)
    private static void bbs$alignSolarSources(String name, String vertex, String geometry, String tessControl,
        String tessEval, String fragment, Parameters parameters, CallbackInfoReturnable<Map<PatchShaderType, String>> info)
    {
        info.setReturnValue(IrisSolarAdapter.patch(name, info.getReturnValue()));
    }
}
