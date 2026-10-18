package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.ProjectionCache;

import net.minecraft.client.renderer.ProjectionMatrixBuffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

/** Every engine projection upload goes through this buffer, which re-uploads only on change. */
@Mixin(ProjectionMatrixBuffer.class)
public class ProjectionMatrixBufferMixin
{
    @Inject(method = "writeBuffer", at = @At("RETURN"))
    private void bbs$recordProjection(Matrix4f matrix, CallbackInfoReturnable<GpuBufferSlice> callback)
    {
        ProjectionCache.recordPersistent(callback.getReturnValue(), matrix);
    }
}
