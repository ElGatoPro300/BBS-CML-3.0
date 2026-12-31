package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.rendering.panorama.PackLensPatches;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.iris.ShadowDitherProcessor;

import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(JcppProcessor.class)
public class JcppProcessorMixin
{
    @ModifyVariable(
        method = "glslPreprocessSource(Ljava/lang/String;Ljava/lang/Iterable;Lnet/irisshaders/iris/shaderpack/option/RealtimeSettings;)Ljava/lang/String;",
        at = @At("HEAD"),
        ordinal = 0,
        remap = false
    )
    private static String returnClean(String source)
    {
        return PackLensPatches.process(ShadowDitherProcessor.process(ShaderCurves.processSource(source)));
    }
}
