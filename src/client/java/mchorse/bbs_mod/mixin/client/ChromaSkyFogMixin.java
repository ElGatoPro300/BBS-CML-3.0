package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Fog;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.world.ClientWorld;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Vector4f;

@Mixin(BackgroundRenderer.class)
public class ChromaSkyFogMixin
{
    @Inject(method = "getFogColor", at = @At("HEAD"), cancellable = true)
    private static void bbs$chromaFogColor(Camera camera, float delta, ClientWorld world, int distance, float skyDarkness, CallbackInfoReturnable<Vector4f> info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();

            info.setReturnValue(new Vector4f(color.r, color.g, color.b, 1F));
        }
    }

    @Inject(method = "applyFog", at = @At("HEAD"), cancellable = true)
    private static void bbs$chromaFog(Camera camera, BackgroundRenderer.FogType type, Vector4f color, float distance, boolean thick, float delta, CallbackInfoReturnable<Fog> info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color chroma = ChromaSkyRenderer.getActiveColor();

            info.setReturnValue(new Fog(0F, Float.MAX_VALUE, FogShape.SPHERE, chroma.r, chroma.g, chroma.b, 1F));
        }
    }
}
