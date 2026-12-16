package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;

import java.util.Collection;

/** Supplies BBS uniform blocks to engine render passes, which require every declared uniform. */
@Mixin(FrontendRenderPass.class)
public abstract class FrontendRenderPassMixin
{
    @Shadow
    private FrontendRenderPipeline boundPipeline;

    @Inject(method = "validateDraw", at = @At("HEAD"))
    private void bbs$applyUniformBlocks(Collection<String> dynamicUniforms, boolean indexed, boolean indirect, CallbackInfo info)
    {
        if (this.boundPipeline != null)
        {
            BBSUniforms.apply((RenderPass) (Object) this, this.boundPipeline.uniforms());
        }
    }
}
