package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;

import net.irisshaders.iris.pipeline.programs.ExtendedShader;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Iris makes the programs of a pack leave out what has less than a tenth of alpha, the opacity of the form included: what fades is drawn with
 * a lower limit, so it is seen until it has no opacity. The shadow has rules of its own.
 */
@Mixin(ExtendedShader.class)
public class ExtendedShaderFadeMixin
{
    @ModifyArg(
        /* The name of the game while it is developed, and the one it has when it is played */
        method = {"apply", "method_34586"},
        at = @At(value = "INVOKE", target = "Lnet/irisshaders/iris/uniforms/CapturedRenderingState;setCurrentAlphaTest(F)V"),
        remap = false,
        require = 0
    )
    private float bbs$fade(float limit)
    {
        return BBSRendering.isIrisShadowPass() ? limit : BBSModClient.getSoftTransparency().getFade().cut(limit);
    }
}
