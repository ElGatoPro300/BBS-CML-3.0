package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.ProjectionCache;

import net.minecraft.client.render.RawProjectionMatrix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;

@Mixin(RawProjectionMatrix.class)
public class RawProjectionMatrixMixin
{
    @Inject(method = "set", at = @At("RETURN"))
    private void bbs$recordProjection(Matrix4f matrix, CallbackInfoReturnable<GpuBufferSlice> callback)
    {
        ProjectionCache.recordPersistent(callback.getReturnValue(), matrix);
    }
}
