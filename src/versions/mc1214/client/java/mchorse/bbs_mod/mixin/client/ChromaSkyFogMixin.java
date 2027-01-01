package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Vector4f;

import com.mojang.blaze3d.shaders.FogShape;

@Mixin(FogRenderer.class)
public class ChromaSkyFogMixin
{
    @Inject(method = "computeFogColor", at = @At("HEAD"), cancellable = true)
    private static void bbs$chromaFogColor(Camera camera, float delta, ClientLevel world, int distance, float skyDarkness, CallbackInfoReturnable<Vector4f> info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();

            info.setReturnValue(new Vector4f(color.r, color.g, color.b, 1F));
        }
    }

    @Inject(method = "setupFog", at = @At("HEAD"), cancellable = true)
    private static void bbs$chromaFog(Camera camera, FogRenderer.FogMode type, Vector4f color, float distance, boolean thick, float delta, CallbackInfoReturnable<FogParameters> info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color chroma = ChromaSkyRenderer.getActiveColor();

            info.setReturnValue(new FogParameters(0F, Float.MAX_VALUE, FogShape.SPHERE, chroma.r, chroma.g, chroma.b, 1F));
        }
    }
}
