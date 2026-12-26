package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.FsKeyframeBaker;
import mchorse.bbs_mod.film.converter.domain.tracks.FsMotion;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.HashSet;
import java.util.Set;

/**
 * Reads BBS 2 {@code $anim} wrappers (a static value {@code v} alongside an optional keyframe {@code track}) and normalizes
 * channels so 3.0 can play them.
 */
public final class Bbs2Values
{
    public static final String ANIM = "$anim";

    private static final String VALUE = "v";
    private static final String TRACK = "track";
    private static final double HALF_TURN_DEG = 180D;
    private static final double HALF_TURN_RAD = Math.PI;

    private static final Set<String> STEPPED = Set.of("boolean", "integer", "string", "block_state", "item_stack");
    private static final Set<String> SUPPORTED = new HashSet<>(Interpolations.MAP.keySet());

    static
    {
        SUPPORTED.add(FsMotion.STEP_TICK);
    }

    private Bbs2Values()
    {}

    /** Whether {@code data} is a BBS 2 {@code $anim} wrapper. */
    public static boolean isAnimated(BaseType data)
    {
        return data instanceof MapType map && map.get(ANIM) instanceof MapType;
    }

    /** The static value inside {@code $anim}, or {@code data} itself when not wrapped. */
    public static BaseType value(BaseType data)
    {
        if (data instanceof MapType map && map.get(ANIM) instanceof MapType anim)
        {
            return anim.get(VALUE);
        }

        return data;
    }

    /** The keyframe channel inside {@code $anim}, or {@code null} when absent. */
    public static MapType track(BaseType data)
    {
        if (data instanceof MapType map && map.get(ANIM) instanceof MapType anim && anim.get(TRACK) instanceof MapType channel)
        {
            return channel;
        }

        return null;
    }

    /** Whether {@code data} carries a non-empty animation track. */
    public static boolean hasTrack(BaseType data)
    {
        MapType channel = track(data);

        return channel != null && !channel.getList("keyframes").isEmpty();
    }

    /**
     * Turns a BBS 2 field (either a static value or an {@code $anim} wrapper) into a 3.0 keyframe channel.
     *
     * @param defaultType the 3.0 channel type used when {@code data} is static or its track omits {@code type}
     */
    public static MapType toChannel(BaseType data, String defaultType, MigrationContext context)
    {
        MapType track = track(data);

        if (track != null && !track.getList("keyframes").isEmpty())
        {
            MapType copy = track.copy().asMap();

            if (!copy.has("type") && defaultType != null)
            {
                copy.putString("type", defaultType);
            }

            normalizeChannel(copy, context);

            return copy;
        }

        BaseType staticValue = value(data);

        if (staticValue == null)
        {
            return null;
        }

        return singleKeyframe(defaultType != null ? defaultType : inferType(staticValue), staticValue);
    }

    /** Creates a channel with a single keyframe at tick 0 holding {@code value}. */
    public static MapType singleKeyframe(String type, BaseType value)
    {
        MapType channel = FsChannels.create(type);
        MapType key = new MapType();

        key.putFloat("tick", 0F);
        key.put("value", value.copy());
        channel.getList("keyframes").add(key);

        return channel;
    }

    /**
     * Normalizes a BBS 2 channel in place: converts legacy {@code virtualEnabled} keyframes, normalizes interpolations, and bakes
     * segments 3.0 cannot play natively.
     */
    public static void normalizeChannel(MapType channel, MigrationContext context)
    {
        boolean stepped = STEPPED.contains(channel.getString("type"));

        for (BaseType entry : channel.getList("keyframes"))
        {
            if (!(entry instanceof MapType key))
            {
                continue;
            }

            key.remove("filled");
            convertVirtualShift(key);

            if (!key.has("interp"))
            {
                if (stepped)
                {
                    key.putString("interp", Interpolations.CONST.getKey());
                }
            }
            else if (!SUPPORTED.contains(InterpolationMigration.id(key.get("interp"))))
            {
                key.put("interp", InterpolationMigration.normalize(key.get("interp"), context));
            }
        }

        FsKeyframeBaker.bake(channel, context);
    }

    /**
     * Reports scalar rotation channels whose consecutive keyframes jump by more than half a turn (Q2: 3.0 keeps full turns while
     * BBS 2 had an unsaved shortest-path option).
     */
    public static void reportRotationJumps(MapType channel, String name, boolean radians, MigrationContext context)
    {
        ListType keys = channel.getList("keyframes");
        double limit = radians ? HALF_TURN_RAD : HALF_TURN_DEG;
        Double previous = null;

        for (BaseType entry : keys)
        {
            if (!(entry instanceof MapType key) || key.get("value") == null || !key.get("value").isNumeric())
            {
                continue;
            }

            double current = key.get("value").asNumeric().doubleValue();

            if (previous != null && Math.abs(current - previous) > limit)
            {
                context.issue("approximation", "rotation.jump." + name);

                return;
            }

            previous = current;
        }
    }

    /** Reports transform or bone-pose channels where any rotation axis jumps by more than 180 degrees (pi radians). */
    public static void reportTransformRotationJumps(MapType channel, String name, MigrationContext context)
    {
        ListType keys = channel.getList("keyframes");
        double[] previous = null;

        for (BaseType entry : keys)
        {
            if (!(entry instanceof MapType key) || !(key.get("value") instanceof MapType value))
            {
                continue;
            }

            double[] rotation = readRotation(value);

            if (previous != null && exceedsHalfTurn(previous, rotation))
            {
                context.issue("approximation", "rotation.jump." + name);

                return;
            }

            previous = rotation;
        }
    }

    /** Converts legacy BBS 2 {@code virtualEnabled} mid-point timing into {@code motion_shift} when present. */
    private static void convertVirtualShift(MapType key)
    {
        if (!key.has("virtualEnabled"))
        {
            return;
        }

        boolean enabled = key.getBool("virtualEnabled");

        if (enabled && !key.has("motion_shift") && key.has("virtualX"))
        {
            key.putDouble("motion_shift", key.getDouble("virtualX") - 0.5D);
        }

        key.remove("virtualEnabled");
        key.remove("virtualX");
        key.remove("virtualY");
    }

    private static double[] readRotation(MapType transform)
    {
        ListType r = transform.getList("r");

        return r.size() >= 3
            ? new double[] {r.getDouble(0), r.getDouble(1), r.getDouble(2)}
            : new double[] {0D, 0D, 0D};
    }

    private static boolean exceedsHalfTurn(double[] a, double[] b)
    {
        return Math.abs(b[0] - a[0]) > HALF_TURN_RAD
            || Math.abs(b[1] - a[1]) > HALF_TURN_RAD
            || Math.abs(b[2] - a[2]) > HALF_TURN_RAD;
    }

    private static String inferType(BaseType value)
    {
        if (value.isString())
        {
            return "string";
        }

        if (value.isNumeric())
        {
            return "double";
        }

        return "double";
    }
}
