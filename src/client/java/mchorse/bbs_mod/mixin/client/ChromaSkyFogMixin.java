package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.world.ClientWorld;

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
    public abstract GpuBufferSlice getFogBuffer(FogRenderer.FogType fogType);

    @Inject(method = "applyFog", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaFogColor(Camera camera, int viewDistance, RenderTickCounter tickCounter, float skyDarkness, ClientWorld world, CallbackInfoReturnable<Vector4f> info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();

            info.setReturnValue(new Vector4f(color.r, color.g, color.b, 1F));
        }
    }

    @Inject(method = "getFogBuffer", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaFogBuffer(FogRenderer.FogType fogType, CallbackInfoReturnable<GpuBufferSlice> info)
    {
        if (fogType != FogRenderer.FogType.NONE && BBSRendering.isChromaSkyEnabled())
        {
            info.setReturnValue(this.getFogBuffer(FogRenderer.FogType.NONE));
        }
    }
}
