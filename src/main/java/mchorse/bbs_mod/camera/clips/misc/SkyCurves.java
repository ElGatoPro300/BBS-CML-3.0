package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The curves of a {@link CurveClip} that change the sky. Without one of them, the world has its own. */
public final class SkyCurves
{
    public static final String SKY_COLOR = "sky_color";
    public static final String STARS_COLOR = "stars_color";
    /** A picture instead of the sky, its {@link Shape} and its turn in degrees. */
    public static final String PICTURE = "sky_picture";
    public static final String PICTURE_SHAPE = "sky_picture_shape";
    public static final String PICTURE_ROTATION = "sky_picture_rotation";
    public static final String CLOUDS = "clouds";
    public static final String CLOUDS_COLOR = "clouds_color";
    public static final String CLOUDS_HEIGHT = "clouds_height";
    /** How far they went, in blocks, instead of what the clock of the world says. */
    public static final String CLOUDS_OFFSET = "clouds_offset";
    public static final String FOG_COLOR = "fog_color";
    /** Where nothing else is seen, in blocks, and how long it takes to get there. */
    public static final String FOG_DISTANCE = "fog_distance";
    public static final String FOG_SIZE = "fog_size";

    private static final Map<String, IKeyframeFactory<?>> FACTORIES = new LinkedHashMap<>();

    static
    {
        FACTORIES.put(SKY_COLOR, KeyframeFactories.COLOR);
        FACTORIES.put(STARS_COLOR, KeyframeFactories.COLOR);
        FACTORIES.put(PICTURE, KeyframeFactories.LINK);
        FACTORIES.put(PICTURE_SHAPE, KeyframeFactories.DOUBLE);
        FACTORIES.put(PICTURE_ROTATION, KeyframeFactories.DOUBLE);
        FACTORIES.put(CLOUDS, KeyframeFactories.BOOLEAN);
        FACTORIES.put(CLOUDS_COLOR, KeyframeFactories.COLOR);
        FACTORIES.put(CLOUDS_HEIGHT, KeyframeFactories.DOUBLE);
        FACTORIES.put(CLOUDS_OFFSET, KeyframeFactories.DOUBLE);
        FACTORIES.put(FOG_COLOR, KeyframeFactories.COLOR);
        FACTORIES.put(FOG_DISTANCE, KeyframeFactories.DOUBLE);
        FACTORIES.put(FOG_SIZE, KeyframeFactories.DOUBLE);
    }

    /** Around what the picture is; the number of the curve is the place in this list. */
    public enum Shape
    {
        NONE, FLAT, SPHERE, BOX, UNFOLDED_BOX;

        /** @param value {@code null} without a curve */
        public static Shape of(Double value)
        {
            return value == null || !Double.isFinite(value) ? FLAT : values()[(int) Math.clamp(Math.round(value), 0L, values().length - 1L)];
        }
    }

    /** All of them, in the order they are listed. */
    public static List<String> getIds()
    {
        return List.copyOf(FACTORIES.keySet());
    }

    public static boolean isSky(String id)
    {
        return id != null && FACTORIES.containsKey(id);
    }

    /** The kind of keyframes of a curve, or {@code null} when it is not of the sky. */
    static IKeyframeFactory<?> getFactory(String id)
    {
        return FACTORIES.get(id);
    }

    private SkyCurves()
    {}
}
