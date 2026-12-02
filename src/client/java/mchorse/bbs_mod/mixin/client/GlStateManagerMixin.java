package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

@Mixin(GlStateManager.class)
public abstract class GlStateManagerMixin
{
    /** The blend the glint replaced for the draw in progress (see GlintModelPass#beforeDraw) */
    private static int[] bbs$glintBlend;

    /** The draws of the game made while a glint is drawn with the program of the game (quads, meshes) get the blend of the glint after the program was bound */
    @Inject(method = "_drawElements", at = @At("HEAD"))
    private static void bbs$glintBlendBefore(int mode, int count, int type, long indices, CallbackInfo info)
    {
        bbs$glintBlend = GlintModelPass.beforeDraw();
    }

    @Inject(method = "_drawElements", at = @At("RETURN"))
    private static void bbs$glintBlendAfter(int mode, int count, int type, long indices, CallbackInfo info)
    {
        GlintModelPass.afterDraw(bbs$glintBlend);
        bbs$glintBlend = null;
    }

    /**
     * Every shader program is made current through this call, the vanilla {@code GlProgram#bind} and the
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
