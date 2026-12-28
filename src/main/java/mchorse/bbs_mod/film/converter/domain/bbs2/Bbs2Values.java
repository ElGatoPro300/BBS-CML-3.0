package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.FsKeyframeBaker;
import mchorse.bbs_mod.film.converter.domain.tracks.FsMotion;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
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

    /** How far from the ends the middle of a segment can be placed in the films from before {@code motion_shift}. */
    private static final double VIRTUAL_MARGIN = 0.0001D;

    /** The types whose value stays the same until the next keyframe. */
    private static final Set<String> STEPPED = Set.of("boolean", "string", "link", "block_state", "item_stack");
    private static final Set<String> NUMBERS = Set.of("double", "float", "integer", "long");
    private static final Set<String> SUPPORTED = new HashSet<>(Interpolations.MAP.keySet());

    static
    {
        SUPPORTED.add(FsMotion.STEP_TICK);
    }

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

    /** Changes the value an animated field has when its track is not used. */
    public static void setValue(BaseType data, BaseType value)
    {
        data.asMap().getMap(ANIM).put(VALUE, value);
    }

    /** The number a field stands for when it is not animated. */
    public static double number(BaseType data, double fallback)
    {
        BaseType value = value(data);

        return value != null && value.isNumeric() ? value.asNumeric().doubleValue() : fallback;
    }

    /** What a channel of numbers is worth at a tick, 0 when it is empty. */
    public static double sample(MapType channel, float tick)
    {
        return FsChannels.numbers(channel).interpolate(tick, 0D);
    }

    /** An animated field with the given track. */
    public static MapType wrap(MapType track)
    {
        MapType wrapper = new MapType();
        MapType anim = new MapType();

        anim.put(TRACK, track);
        wrapper.put(ANIM, anim);

        return wrapper;
    }

    /** The value a field starts with: the one of its first keyframe when it is animated, since nobody sees the other. */
    public static BaseType first(BaseType data)
    {
        if (hasTrack(data) && track(data).getList("keyframes").get(0) instanceof MapType key && key.get("value") != null)
        {
            return key.get("value");
        }

        return value(data);
    }

    /**
     * Turns a BBS 2 field (either a static value or an {@code $anim} wrapper) into a 3.0 keyframe channel.
     *
     * @param type the type of the channel in 3.0
     * @return the channel, or {@code null} when there is no value
     */
    public static MapType toChannel(BaseType data, String type, MigrationContext context)
    {
        if (hasTrack(data))
        {
            MapType copy = track(data).copy().asMap();

            if (!copy.has("type") || NUMBERS.contains(type))
            {
                copy.putString("type", type);
            }

            normalizeChannel(copy, context);

            return copy;
        }

        BaseType value = value(data);

        return value == null ? null : singleKeyframe(type, value);
    }

    /** The channel of a number, with a single keyframe when the field is missing or not animated. */
    public static MapType numbers(BaseType data, double fallback, MigrationContext context)
    {
        return hasTrack(data) ? toChannel(data, "double", context) : singleKeyframe("double", new DoubleType(number(data, fallback)));
    }

    /** Leaves in every field of a map, also in the maps inside it, a plain value; the animations that get lost are reported. */
    public static void flatten(MapType map, MigrationContext context)
    {
        for (String key : new ArrayList<>(map.keys()))
        {
            BaseType data = map.get(key);

            if (isAnimated(data))
            {
                BaseType first = first(data);

                if (hasTrack(data))
                {
                    context.issue("archived_field", key + ".animation");
                }

                map.remove(key);

                if (first != null)
                {
                    map.put(key, first.copy());
                }
            }
            else if (data instanceof MapType inner && !(inner.get("keyframes") instanceof ListType))
            {
                flatten(inner, context);
            }
        }
    }

    /** Whether the value of a channel stays the same until its next keyframe. */
    public static boolean isStepped(MapType channel)
    {
        return STEPPED.contains(channel.getString("type"));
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
        boolean stepped = isStepped(channel);

        for (BaseType entry : channel.getList("keyframes"))
        {
            if (!(entry instanceof MapType key))
            {
                continue;
            }

            key.remove("filled");
            convertVirtualShift(key);

            if (stepped)
            {
                key.putString("interp", Interpolations.CONST.getKey());
                key.remove("motion_shift");
            }
            else if (key.has("interp") && !SUPPORTED.contains(InterpolationMigration.id(key.get("interp"))))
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

    /**
     * Before {@code motion_shift} a segment had a virtual keyframe: at {@code virtualSource} of the way between the values it was
     * {@code virtualTarget} of the way between the ticks.
     */
    private static void convertVirtualShift(MapType key)
    {
        if (key.getBool("virtualEnabled") && !key.has("motion_shift"))
        {
            double source = virtual(key, "virtualSource");
            double target = virtual(key, "virtualTarget");
            double middle = target * (1D - source) / (source + target - 2D * source * target);

            key.putDouble("motion_shift", middle - 0.5D);
        }

        key.remove("virtualEnabled");
        key.remove("virtualSource");
        key.remove("virtualTarget");
    }

    private static double virtual(MapType key, String id)
    {
        return MathUtils.clamp(key.getDouble(id, 0.5D), VIRTUAL_MARGIN, 1D - VIRTUAL_MARGIN);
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

    private Bbs2Values()
    {}
}
