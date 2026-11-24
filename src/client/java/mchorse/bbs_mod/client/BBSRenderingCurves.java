package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.client.world.WorldControlHelper;
import mchorse.bbs_mod.utils.iris.ShaderCurves;

import net.minecraft.client.MinecraftClient;

import java.util.Map;

/**
 * Evaluates active camera curve overrides (sun rotation, time of day, brightness,
 * weather, and chroma sky) for {@link BBSRendering}.
 */
final class BBSRenderingCurves
{
    private BBSRenderingCurves()
    {}

    static float getSunPathRotationDegrees()
    {
        if (MinecraftClient.getInstance().isOnThread()
            && BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double value = values.get(CurveClip.SUN_PATH_ROTATION);

            if (value == null)
            {
                value = values.get(CurveClip.SHADER_CURVES_PREFIX + CurveClip.SUN_PATH_ROTATION);
            }

            if (value != null && Double.isFinite(value))
            {
                return (float) (value % 360D);
            }
        }

        return WorldControlHelper.getSunPathRotation();
    }

    static Long getTimeOfDay()
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double v = values != null ? values.get(ShaderCurves.SUN_ROTATION) : null;

            if (v != null)
            {
                return (long) (v * 1000L);
            }
        }

        return null;
    }

    static Double getBrightness()
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double v = values != null ? values.get(ShaderCurves.BRIGHTNESS) : null;

            if (v != null)
            {
                return v;
            }
        }

        Double worldGamma = WorldControlHelper.getGammaOverride();

        if (worldGamma != null)
        {
            return worldGamma;
        }

        return null;
    }

    static Double getWeather()
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double v = values != null ? values.get(ShaderCurves.WEATHER) : null;

            if (v != null)
            {
                return v;
            }
        }

        return null;
    }

    static boolean isChromaSkyEnabled()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_ENABLED);

        return value == null ? BBSSettings.chromaSkyEnabled.get() : value != 0D;
    }

    static boolean isChromaSkyTerrain()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_TERRAIN);

        return value == null ? BBSSettings.chromaSkyTerrain.get() : value != 0D;
    }

    static boolean isChromaSkyClouds()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_CLOUDS);

        return value == null ? BBSSettings.chromaSkyClouds.get() : value != 0D;
    }

    static float getChromaSkyBillboard()
    {
        Double value = getChromaSkyValue(CurveClip.CHROMA_SKY_BILLBOARD);

        return value == null ? BBSSettings.chromaSkyBillboard.get() : (float) Math.max(0D, Math.min(value, 256D));
    }

    static Integer getChromaSkyColorArgb()
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Integer> values = CurveClip.getColorValues(controller.getContext());

            if (values != null)
            {
                return values.get(CurveClip.CHROMA_SKY_COLOR);
            }
        }

        return null;
    }

    private static Double getChromaSkyValue(String id)
    {
        if (MinecraftClient.getInstance().isOnThread()
            && BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Double value = CurveClip.getValues(controller.getContext()).get(id);

            if (value != null && Double.isFinite(value))
            {
                return value;
            }
        }

        return null;
    }
}
