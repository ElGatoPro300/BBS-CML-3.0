package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Axes of a Trail in a film, built from the replay's keys: the length of the
 * path (entity position plus the form transform) or a warped time (the
 * integral of the keyed {@code time_density}). Each axis is a lazy table kept
 * per replay and Trail, built only over the zones where the Trail is enabled
 * and only as far as the film has been asked about; any edit of the replay's
 * keys, properties or modifiers drops the tables. Zero-UI.
 */
public final class TrailFilmAxes
{
    public static final double STEP = 0.25D;

    private static final Map<Replay, Entry> CACHE = new WeakHashMap<>();

    private TrailFilmAxes()
    {
    }

    /** The tables of one replay; the revision moves when something they depend on is edited. */
    private static final class Entry
    {
        int revision;
        final Map<String, Cached> axes = new HashMap<>();
        /** The paths of the copies a Trail follows; they also depend on the other replays, which the copies turn around. */
        final Map<String, Kept> copies = new HashMap<>();
    }

    private record Cached(int revision, boolean enabled, double breakDistance, float density, TrailLazyAxis axis)
    {
    }

    private record Kept(Object key, TrailAxis axis)
    {
    }

    /**
     * @param distance path length when true, warped time when false
     * @return the axis of the Trail in the replay, or {@code null} for plain time (no density keys or value)
     */
    public static TrailAxis axis(Replay replay, TrailModifier trail, ModifierKeyframeContext context, boolean distance)
    {
        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        String id = trail.instanceId.get();

        if (!distance && trail.timeDensity.get() == 1F && !hasDensityKeys(maps, id))
        {
            return null;
        }

        Entry entry = entry(replay);
        String key = id + (distance ? "#path" : "#time");
        boolean enabled = trail.enabled.get();
        Cached cached = entry.axes.get(key);

        if (cached == null
            || cached.revision() != entry.revision
            || cached.enabled() != enabled
            || cached.breakDistance() != trail.breakDistance.get()
            || cached.density() != trail.timeDensity.get())
        {
            TrailLazyAxis axis = distance ? path(replay, trail, context) : warped(replay, trail, context);

            cached = new Cached(entry.revision, enabled, trail.breakDistance.get(), trail.timeDensity.get(), axis);
            entry.axes.put(key, cached);
        }

        return cached.axis();
    }

    private static boolean hasDensityKeys(ModifierKeyframeMaps maps, String id)
    {
        if (maps == null)
        {
            return false;
        }

        KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.path(id, "time_density"));

        return channel != null && !channel.isEmpty();
    }

    /** What the Trails of a replay need to follow the copies of the generators after them. */
    public static CopyEnvironment.FormPath path(Replay replay, ModifierKeyframeContext context)
    {
        return new CopyEnvironment.FormPath()
        {
            @Override
            public double[] position(double time)
            {
                double[] at = TrailFilmAxes.position(replay, time);

                /* The body yaw turns the offsets that are in the frame of the form */
                return new double[] {at[0], at[1], at[2], replay.keyframes.bodyYaw.interpolate((float) time, 0D)};
            }

            @Override
            public boolean active(TrailModifier trail, double time)
            {
                return isEnabled(replay.modifierKeyframes, context, trail, time);
            }

            @Override
            public TrailAxis kept(String slot, Object key, Supplier<TrailAxis> path)
            {
                Map<String, Kept> copies = entry(replay).copies;
                Kept kept = copies.get(slot);

                if (kept == null || !kept.key().equals(key))
                {
                    kept = new Kept(key, path.get());
                    copies.put(slot, kept);
                }

                return kept.axis();
            }
        };
    }

    /** A number that changes with every edit of what moves the replay: its tracks, its properties and its modifiers. */
    public static int revision(Replay replay)
    {
        return entry(replay).revision;
    }

    private static Entry entry(Replay replay)
    {
        Entry entry = CACHE.get(replay);

        return entry == null ? watch(replay) : entry;
    }

    private static Entry watch(Replay replay)
    {
        Entry entry = new Entry();
        IValueListener changed = (value, flag) ->
        {
            entry.revision += 1;
            entry.axes.clear();
            entry.copies.clear();
        };

        replay.keyframes.postCallback(changed);
        replay.properties.postCallback(changed);
        replay.modifierKeyframes.postCallback(changed);
        replay.contextModifiers.postCallback(changed);

        if (replay.getParent() != null)
        {
            replay.getParent().postCallback((value, flag) -> entry.copies.clear());
        }

        CACHE.put(replay, entry);

        return entry;
    }

    private static TrailLazyAxis warped(Replay replay, TrailModifier trail, ModifierKeyframeContext context)
    {
        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        String id = trail.instanceId.get();

        return new TrailLazyAxis(
            0D,
            STEP,
            (t) -> isEnabled(maps, context, trail, t),
            (t, step) -> Math.max(0F, ModifierParamResolver.resolveFloat(
                context, maps, null, id, "time_density", (float) t, trail.timeDensity.get()
            )) * step,
            1D
        );
    }

    private static TrailLazyAxis path(Replay replay, TrailModifier trail, ModifierKeyframeContext context)
    {
        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        double breakDistance = trail.breakDistance.get();

        return new TrailLazyAxis(
            0D,
            STEP,
            (t) -> isEnabled(maps, context, trail, t),
            (t, step) ->
            {
                double[] from = position(replay, t);
                double[] to = position(replay, t + step);

                return TrailPath.increment(to[0] - from[0], to[1] - from[1], to[2] - from[2], breakDistance);
            },
            0D
        );
    }

    private static boolean isEnabled(ModifierKeyframeMaps maps, ModifierKeyframeContext context, TrailModifier trail, double time)
    {
        return !trail.isMuted() && ModifierParamResolver.resolveBoolean(
            context, maps, null, trail.instanceId.get(), "enabled", (float) time, trail.enabled.get()
        );
    }

    /** World position of the form root at a tick: the replay's position keys plus the form transform keys. */
    public static double[] position(Replay replay, double time)
    {
        float tick = (float) time;
        double x = replay.keyframes.x.interpolate(tick);
        double y = replay.keyframes.y.interpolate(tick);
        double z = replay.keyframes.z.interpolate(tick);
        KeyframeChannel<?> channel = replay.properties.properties.get("transform");

        if (channel != null && !channel.isEmpty() && channel.interpolate(tick) instanceof Transform transform)
        {
            x += transform.translate.x;
            y += transform.translate.y;
            z += transform.translate.z;
        }

        return new double[] {x, y, z};
    }
}
