package mchorse.bbs_mod.mixin.client.iris;

import net.irisshaders.iris.gl.texture.DepthBufferFormat;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.targets.RenderTargets;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.renderpearl.api.textures.GpuTexture;

/** Separate preview/export framebuffers can share a version but never a depth attachment. */
@Mixin(value = RenderTargets.class, remap = false)
public class RenderTargetsDepthMixin
{
    @Shadow private GpuTexture currentDepthTexture;
    @Shadow private int cachedDepthBufferVersion;

    @Inject(method = "resizeIfNeeded", at = @At("HEAD"))
    private void bbs$invalidateReplacedDepth(int version, GpuTexture depth, int width, int height, DepthBufferFormat format,
        PackDirectives directives, CallbackInfoReturnable<Boolean> info)
    {
        if (this.currentDepthTexture != depth)
        {
            /* Let Iris perform its normal attachment and copy-strategy invalidation. */
            this.cachedDepthBufferVersion = version ^ 1;
        }
    }
}
