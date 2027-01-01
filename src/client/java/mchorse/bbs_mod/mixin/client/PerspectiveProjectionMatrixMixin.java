package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.ProjectionCache;

import net.minecraft.client.renderer.CachedPerspectiveProjectionMatrixBuffer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;

/** Rebuilds and uploads its matrix only when dimensions change. */
@Mixin(CachedPerspectiveProjectionMatrixBuffer.class)
public class PerspectiveProjectionMatrixMixin
{
    @Shadow @Final private GpuBufferSlice bufferSlice;

    @Inject(method = "createProjectionMatrix", at = @At("RETURN"))
    private void bbs$recordProjection(CallbackInfoReturnable<Matrix4f> callback)
    {
        ProjectionCache.recordPersistent(this.bufferSlice, callback.getReturnValue());
    }
}
