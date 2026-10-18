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

/** Keeps Iris depth attachments in sync when the main render target is replaced. */
@Mixin(value = RenderTargets.class, remap = false)
public abstract class RenderTargetsMixin
{
    @Shadow private GpuTexture currentDepthTexture;
    @Shadow private int cachedDepthBufferVersion;

    @Inject(method = "resizeIfNeeded", at = @At("HEAD"))
    private void bbs$refreshDepthAttachment(int depthVersion, GpuTexture depthTexture, int width, int height, DepthBufferFormat format, PackDirectives directives, CallbackInfoReturnable<Boolean> info)
    {
        if (this.currentDepthTexture != depthTexture)
        {
            /* Versions belong to individual targets; equal counters do not imply equal
             * textures. Let Iris reattach the new depth texture through its normal path. */
            this.cachedDepthBufferVersion = depthVersion ^ 1;
        }
    }
}
