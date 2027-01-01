package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.client.world.WorldControlHelper;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.WorldFilmController;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.views.MatteBackdrop;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.VideoRecorder;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.iris.ShaderCurves;

import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.function.Function;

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

    /** A transparent video puts its own colors behind the film, whatever the chroma sky is. */
    private static MatteBackdrop getMatteBackdrop()
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();

        return recorder == null ? null : recorder.getMatte().getBackdrop();
    }

    static boolean isChromaSkyEnabled()
    {
        MatteBackdrop backdrop = getMatteBackdrop();

        if (backdrop != null)
        {
            return true;
        }

        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_ENABLED);

        return value == null ? BBSSettings.chromaSkyEnabled.get() : value != 0D;
    }

    static boolean isChromaSkyTerrain()
    {
        MatteBackdrop backdrop = getMatteBackdrop();

        if (backdrop != null)
        {
            return backdrop.world().terrain();
        }

        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_TERRAIN);

        return value == null ? BBSSettings.chromaSkyTerrain.get() : value != 0D;
    }

    static boolean isChromaSkyClouds()
    {
        MatteBackdrop backdrop = getMatteBackdrop();

        if (backdrop != null)
        {
            return false;
        }

        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_CLOUDS);

        return value == null ? BBSSettings.chromaSkyClouds.get() : value != 0D;
    }

    static float getChromaSkyBillboard()
    {
        MatteBackdrop backdrop = getMatteBackdrop();

        if (backdrop != null)
        {
            return backdrop.billboard();
        }

        Double value = getFiniteCurveValue(CurveClip.CHROMA_SKY_BILLBOARD);

        return value == null ? BBSSettings.chromaSkyBillboard.get() : (float) MathUtils.clamp(value, 0D, 256D);
    }

    static Integer getChromaSkyColorArgb()
    {
        MatteBackdrop backdrop = getMatteBackdrop();

        if (backdrop != null)
        {
            return backdrop.color();
        }

        return findCurveColor(CurveClip.CHROMA_SKY_COLOR);
    }

    private static Double getFiniteCurveValue(String id)
    {
        Double value = findCurveDouble(id);

        return value != null && Double.isFinite(value) ? value : null;
    }

    /** A number of a curve of the sky, or {@code null}. */
    static Double getSkyNumber(String id)
    {
        return getFiniteCurveValue(id);
    }

    static Integer getSkyColor(String id)
    {
        return findCurveColor(id);
    }

    static Link getSkyLink(String id)
    {
        return find(CurveClip::getLinkValues, id);
    }

    private static Double findCurveDouble(String key)
    {
        return find(CurveClip::getValues, key);
    }

    private static Integer findCurveColor(String key)
    {
        return find(CurveClip::getColorValues, key);
    }

    private static <T> T find(Function<ClipContext, Map<String, T>> getter, String key)
    {
        if (!Minecraft.getInstance().isSameThread())
        {
            return null;
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController controller)
        {
            Map<String, T> values = getter.apply(controller.getContext());
            T value = values == null ? null : values.get(key);

            if (value != null)
            {
                return value;
            }
        }

        if (BBSModClient.getFilms() != null)
        {
            for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
            {
                if (controller instanceof WorldFilmController worldFilm && worldFilm.getContext() != null)
                {
                    Map<String, T> values = getter.apply(worldFilm.getContext());
                    T value = values == null ? null : values.get(key);

                    if (value != null)
                    {
                        return value;
                    }
                }
            }
        }

        return null;
    }
}
