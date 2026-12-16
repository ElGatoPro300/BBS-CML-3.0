package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Vector4f;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

@Mixin(FogRenderer.class)
public abstract class ChromaSkyFogMixin
{
    @Shadow
    public abstract GpuBufferSlice getBuffer(FogRenderer.FogMode fogMode);

    @Inject(method = "setupFog", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaFogColor(Camera camera, int viewDistance, DeltaTracker deltaTracker, float skyDarkness, ClientLevel level, boolean thickFog, CallbackInfoReturnable<FogData> info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();
            FogData data = new FogData();

            data.color = new Vector4f(color.r, color.g, color.b, 1F);
            data.environmentalStart = Float.MAX_VALUE;
            data.environmentalEnd = Float.MAX_VALUE;
            data.renderDistanceStart = Float.MAX_VALUE;
            data.renderDistanceEnd = Float.MAX_VALUE;
            data.skyEnd = Float.MAX_VALUE;
            data.cloudEnd = Float.MAX_VALUE;

            info.setReturnValue(data);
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
