package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.gl.ShaderProgram;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderProgram.class)
public abstract class ShaderProgramMixin
{
    /**
     * In the Iris shadow pass every program that gets bound receives the "this is a BBS form" uniform,
     * once it is the current program.
     */
    @Inject(method = "bind", at = @At("RETURN"))
    private void bbs$uploadShadowCasterUniform(CallbackInfo info)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            BBSModClient.getShadowCasters().onProgramBound(((ShaderProgram) (Object) this).getGlRef());
        }
    }
}
