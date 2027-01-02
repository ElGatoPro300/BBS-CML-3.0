package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/**
 * Axes of a Trail in a film, built from the replay's keys: the length of the
 * path (entity position plus the form transform, where the groups leave them) or a warped time (the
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
        /** The groups the replay was in, with what they had. */
        List<Group> groups = List.of();
        final Map<String, Cached> axes = new HashMap<>();
        /** The paths of the copies a Trail follows; they also depend on the other replays, which the copies turn around. */
        final Map<String, Kept> copies = new HashMap<>();

        void change()
        {
            this.revision += 1;
            this.axes.clear();
            this.copies.clear();
        }
    }

    /** @param identity of the group itself, which is not kept: it would keep the film */
    private record Group(int identity, int revision, int looping)
    {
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
        DoubleFunction<Matrix4f> groups = ReplayGroups.getTransform(replay);

        return new CopyEnvironment.FormPath()
        {
            @Override
            public CopyEnvironment.FormPlace at(double time)
            {
                return TrailFilmAxes.place(replay, groups, time);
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

    /** A number that changes with every edit of what moves the replay: its tracks, its properties, its modifiers and its groups. */
    public static int revision(Replay replay)
    {
        return entry(replay).revision;
    }

    private static Entry entry(Replay replay)
    {
        Entry entry = watched(replay);
        List<Group> groups = new ArrayList<>();

        for (Replay group : ReplayGroups.ancestors(replay))
        {
            groups.add(new Group(System.identityHashCode(group), watched(group).revision, group.looping.get()));
        }

        if (!groups.equals(entry.groups))
        {
            entry.groups = groups;
            entry.change();
        }

        return entry;
    }

    private static Entry watched(Replay replay)
    {
        Entry entry = CACHE.get(replay);

        return entry == null ? watch(replay) : entry;
    }

    private static Entry watch(Replay replay)
    {
        Entry entry = new Entry();
        IValueListener changed = (value, flag) -> entry.change();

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
        DoubleFunction<Matrix4f> groups = ReplayGroups.getTransform(replay);

        return new TrailLazyAxis(
            0D,
            STEP,
            (t) -> isEnabled(maps, context, trail, t),
            (t, step) ->
            {
                CopyEnvironment.FormPlace from = place(replay, groups, t);
                CopyEnvironment.FormPlace to = place(replay, groups, t + step);

                return TrailPath.increment(to.x() - from.x(), to.y() - from.y(), to.z() - from.z(), breakDistance);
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

    /** The form root in the world at a tick: the replay's position keys plus the form transform keys, where its groups leave them. */
    private static CopyEnvironment.FormPlace place(Replay replay, DoubleFunction<Matrix4f> groups, double time)
    {
        float tick = (float) time;
        Vector3f own = new Vector3f();
        double x = replay.keyframes.x.interpolate(tick);
        double y = replay.keyframes.y.interpolate(tick);
        double z = replay.keyframes.z.interpolate(tick);
        KeyframeChannel<?> channel = replay.properties.properties.get("transform");

        if (channel != null && !channel.isEmpty() && channel.interpolate(tick) instanceof Transform transform)
        {
            own.set(transform.translate);
        }

        return CopyEnvironment.FormPlace.of(x, y, z, own, replay.keyframes.bodyYaw.interpolate(tick, 0D), groups == null ? null : groups.apply(tick));
    }
}
