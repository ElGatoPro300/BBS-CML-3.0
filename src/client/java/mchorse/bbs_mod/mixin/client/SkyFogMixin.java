package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Fog;
import net.minecraft.client.world.ClientWorld;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Vector4f;

/** The fog that a film gives to the air. It goes before {@link PovFogMixin}, whose effects are over any fog. */
@Mixin(value = BackgroundRenderer.class, priority = 900)
public class SkyFogMixin
{
    /** How much of the distance the fog takes when nothing says it. */
    private static final double BBS$FOG_SIZE = 0.2D;

    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private static void bbs$colorFog(Camera camera, float delta, ClientWorld world, int distance, float darkness, CallbackInfoReturnable<Vector4f> info)
    {
        Integer argb = camera.getSubmersionType() == CameraSubmersionType.NONE ? BBSRendering.getSkyColor(SkyCurves.FOG_COLOR) : null;

        if (argb != null)
        {
            Color color = Color.rgba(argb);

            info.setReturnValue(new Vector4f(color.r, color.g, color.b, info.getReturnValue().w));
        }
    }

    @Inject(method = "applyFog", at = @At("RETURN"), cancellable = true)
    private static void bbs$placeFog(Camera camera, BackgroundRenderer.FogType type, Vector4f color, float view, boolean thick, float delta, CallbackInfoReturnable<Fog> info)
    {
        /* The one of the sky is only its horizon */
        Double distance = type == BackgroundRenderer.FogType.FOG_SKY || camera.getSubmersionType() != CameraSubmersionType.NONE ? null : BBSRendering.getSkyNumber(SkyCurves.FOG_DISTANCE);

        if (distance != null)
        {
            Double size = BBSRendering.getSkyNumber(SkyCurves.FOG_SIZE);
            double end = Math.max(0D, distance);
            float start = (float) (end - Math.max(0D, size == null ? end * BBS$FOG_SIZE : size));
            Fog fog = info.getReturnValue();

            info.setReturnValue(new Fog(start, (float) end, fog.shape(), fog.red(), fog.green(), fog.blue(), fog.alpha()));
        }
    }
}
