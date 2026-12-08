package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Vector4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;

@Mixin(FogRenderer.class)
public abstract class ChromaSkyFogMixin
{
    @Shadow
    public abstract GpuBufferSlice getBuffer(FogRenderer.FogMode fogMode);

    @Inject(method = "setupFog", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaFogColor(Camera camera, int viewDistance, DeltaTracker deltaTracker, float skyDarkness, ClientLevel level, CallbackInfoReturnable<Vector4f> info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();

            info.setReturnValue(new Vector4f(color.r, color.g, color.b, 1F));
        }
    }

    @Inject(method = "getBuffer", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaFogBuffer(FogRenderer.FogMode fogMode, CallbackInfoReturnable<GpuBufferSlice> info)
    {
        if (fogMode != FogRenderer.FogMode.NONE && BBSRendering.isChromaSkyEnabled())
        {
            info.setReturnValue(this.getBuffer(FogRenderer.FogMode.NONE));
        }
    }
}
