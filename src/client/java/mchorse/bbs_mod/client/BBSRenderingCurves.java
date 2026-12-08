package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.client.world.WorldControlHelper;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.WorldFilmController;
import mchorse.bbs_mod.utils.iris.ShaderCurves;

import net.minecraft.client.MinecraftClient;

import java.util.Map;

/**
 * Evaluates active camera curve overrides (sun rotation, sun path rotation, time of day,
 * brightness, weather, and chroma sky) for {@link BBSRendering}, supporting both dashboard
 * camera playback and active {@link WorldFilmController} world playback.
 */
final class BBSRenderingCurves
{
    private BBSRenderingCurves()
    {}

    static float getSunPathRotationDegrees()
    {
        Double value = findCurveDouble(CurveClip.SUN_PATH_ROTATION);

        if (value == null)
        {
            value = findCurveDouble(CurveClip.SHADER_CURVES_PREFIX + CurveClip.SUN_PATH_ROTATION);
        }

        if (value != null && Double.isFinite(value))
        {
            return (float) (value % 360D);
        }

        return WorldControlHelper.getSunPathRotation();
    }

    static Long getTimeOfDay()
    {
        Double v = findCurveDouble(ShaderCurves.SUN_ROTATION);

        return v != null ? (long) (v * 1000L) : null;
    }

    static Double getBrightness()
    {
        Double v = findCurveDouble(ShaderCurves.BRIGHTNESS);

        if (v != null)
        {
            return v;
        }

        Double worldGamma = WorldControlHelper.getGammaOverride();

        return worldGamma != null ? worldGamma : null;
    }

    static Double getWeather()
    {
        return findCurveDouble(ShaderCurves.WEATHER);
    }

    static boolean isChromaSkyEnabled()
    {
        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_ENABLED);

        return value == null ? BBSSettings.chromaSkyEnabled.get() : value != 0D;
    }

    static boolean isChromaSkyTerrain()
    {
        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_TERRAIN);

        return value == null ? BBSSettings.chromaSkyTerrain.get() : value != 0D;
    }

    static boolean isChromaSkyClouds()
    {
        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_CLOUDS);

        return value == null ? BBSSettings.chromaSkyClouds.get() : value != 0D;
    }

    static float getChromaSkyBillboard()
    {
        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_BILLBOARD);

        return value == null ? BBSSettings.chromaSkyBillboard.get() : (float) Math.max(0D, Math.min(value, 256D));
    }

    static Integer getChromaSkyColorArgb()
    {
        return findCurveColor(CurveClip.CHROMA_SKY_COLOR);
    }

    private static Double getFiniteCurveValue(String id)
    {
        Double value = findCurveDouble(id);

        return value != null && Double.isFinite(value) ? value : null;
    }

    private static Double findCurveDouble(String key)
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Double> values = CurveClip.getValues(controller.getContext());
            Double v = values == null ? null : values.get(key);

            if (v != null)
            {
                return v;
            }
        }

        if (BBSModClient.getFilms() != null)
        {
            for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
            {
                if (controller instanceof WorldFilmController worldFilm && worldFilm.getContext() != null)
                {
                    Map<String, Double> values = CurveClip.getValues(worldFilm.getContext());
                    Double v = values == null ? null : values.get(key);

                    if (v != null)
                    {
                        return v;
                    }
                }
            }
        }

        return null;
    }

    private static Integer findCurveColor(String key)
    {
        if (!MinecraftClient.getInstance().isOnThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, Integer> values = CurveClip.getColorValues(controller.getContext());
            Integer v = values == null ? null : values.get(key);

            if (v != null)
            {
                return v;
            }
        }

        if (BBSModClient.getFilms() != null)
        {
            for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
            {
                if (controller instanceof WorldFilmController worldFilm && worldFilm.getContext() != null)
                {
                    Map<String, Integer> values = CurveClip.getColorValues(worldFilm.getContext());
                    Integer v = values == null ? null : values.get(key);

                    if (v != null)
                    {
                        return v;
                    }
                }
            }
        }

        return null;
    }
}
