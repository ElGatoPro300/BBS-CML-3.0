package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;

/** Uploads the BBS shadow-caster uniform whenever an OpenGL pipeline binds a program during the Iris shadow pass. */
@Mixin(GlRenderPipeline.class)
public abstract class GlRenderPipelineMixin
{
    @Shadow
    @Final
    private GlProgram program;

    @Inject(method = "bind", at = @At("RETURN"))
    private void bbs$uploadShadowCasterUniform(CallbackInfo info)
    {
        int id = this.program == null ? 0 : this.program.getProgramId();

        if (id > 0 && BBSRendering.isIrisShadowPass())
        {
            BBSModClient.getShadowCasters().onProgramBound(id);
        }
    }
}
