package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

@Mixin(GlStateManager.class)
public abstract class GlStateManagerMixin
{
    /**
     * Every shader program is made current through this call, the vanilla {@code ShaderProgram#bind} and the
     * Iris {@code ExtendedShader#bind} (which does not call super) alike. In the Iris shadow pass the program
     * that was just made current receives the "this is a BBS form" uniform.
     */
    @Inject(method = "_glUseProgram", at = @At("RETURN"))
    private static void bbs$uploadShadowCasterUniform(int program, CallbackInfo info)
    {
        if (program > 0 && BBSRendering.isIrisShadowPass())
        {
            BBSModClient.getShadowCasters().onProgramBound(program);
        }
    }
}
