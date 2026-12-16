package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.groups.GroupCombine;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * What the groups a replay is in do to it when it is drawn: they can hide it, move it as a parent
 * transform, and put their own values on its form. Reads only the tracks a group has; a group with
 * no keyframes changes nothing. The time of a group is the time of the replay, looped by the group.
 */
public final class GroupApplication
{
    private GroupApplication()
    {}

    /** The groups the replay is in, outermost first; empty for a replay at the root. */
    public static List<Replay> ancestors(Replay replay)
    {
        List<Replay> groups = new ArrayList<>();

        if (replay == null || replay.group.get().isEmpty() || !(replay.getParent() instanceof Replays replays))
        {
            return groups;
        }

        List<String> ids = GroupPaths.ids(replay.group.get());
        Map<String, Replay> found = new HashMap<>();

        /* One pass over the film, not one per group of the path */
        for (Replay candidate : replays.getList())
        {
            if (found.size() < ids.size() && candidate.isGroup.get() && ids.contains(candidate.uid.get()))
            {
                found.putIfAbsent(candidate.uid.get(), candidate);
            }
        }

        for (String id : ids)
        {
            Replay group = found.get(id);

            if (group != null)
            {
                groups.add(group);
            }
        }

        return groups;
    }

    /** Whether every group of the replay lets it be shown at that time. */
    public static boolean isVisible(Replay replay, float tick)
    {
        for (Replay group : ancestors(replay))
        {
            if (!group.enabled.get())
            {
                return false;
            }

            float time = GroupCombine.groupTime(group.looping.get(), tick);

            for (String key : new String[] {"visible", "render"})
            {
                KeyframeChannel<?> channel = channel(group, key);

                if (channel != null && Boolean.FALSE.equals(channel.interpolate(time)))
                {
                    return false;
                }
            }
        }

        return true;
    }

    /** Puts the transforms of the groups on the stack, outermost first, as the parent of the form. */
    public static void applyTransforms(MatrixStack stack, Replay replay, float tick)
    {
        for (Replay group : ancestors(replay))
        {
            float time = GroupCombine.groupTime(group.looping.get(), tick);

            for (BaseValue value : group.properties.getAll())
            {
                if (!(value instanceof KeyframeChannel<?> channel) || channel.isEmpty() || !GroupCombine.isParentTransform(channel.getId()))
                {
                    continue;
                }

                if (channel.interpolate(time) instanceof Transform transform && !transform.isDefault())
                {
                    MatrixStackUtils.applyTransform(stack, transform);
                }
            }
        }
    }

    /** Combines ancestor group {@code shadow_size} keyframes onto a member's shadow radius along X. */
    public static float shadowRadius(Replay replay, float tick, float baseRadius)
    {
        return shadowTrack(replay, tick, baseRadius, (source) -> source.keyframes.shadowSize, (channel, time) -> ((Vector2f) channel.interpolate(time)).x, true);
    }

    /** The same for the radius along Z, the other number of the same track. */
    public static float shadowRadiusZ(Replay replay, float tick, float baseRadius)
    {
        return shadowTrack(replay, tick, baseRadius, (source) -> source.keyframes.shadowSize, (channel, time) -> ((Vector2f) channel.interpolate(time)).y, true);
    }

    /** The offset of the shadow ({@code shadow_offset_x}, {@code _y} or {@code _z}); axis 0 is X, 1 is Y and 2 is Z. */
    public static float shadowOffset(Replay replay, float tick, int axis, float baseOffset)
    {
        return shadowTrack(replay, tick, baseOffset, (source) -> axis == 0 ? source.keyframes.shadowOffsetX : axis == 1 ? source.keyframes.shadowOffsetY : source.keyframes.shadowOffsetZ, (channel, time) -> (Float) channel.interpolate(time), false);
    }

    /**
     * The track of the replay replaces the base value and the tracks of its groups go over it, as for the size.
     *
     * @param size whether the value is a size: it cannot go under 0, and the own track only sizes a shadow that is on
     */
    private static float shadowTrack(Replay replay, float tick, float base, Function<Replay, KeyframeChannel<?>> track, BiFunction<KeyframeChannel<?>, Float, Float> read, boolean size)
    {
        float value = base;

        /* The own track of the replay only sizes a shadow that is on; the ones of its groups go over it */
        if ((!size || base > 0F) && !track.apply(replay).isEmpty())
        {
            value = read.apply(track.apply(replay), tick);
        }

        for (Replay group : ancestors(replay))
        {
            KeyframeChannel<?> channel = track.apply(group);

            if (!channel.isEmpty())
            {
                value = read.apply(channel, GroupCombine.groupTime(group.looping.get(), tick));
            }
        }

        return size ? Math.max(0F, value) : value;
    }

    /** Combines ancestor group {@code shadow_opacity} keyframes onto a member's shadow opacity. */
    public static float shadowOpacity(Replay replay, float tick, float baseOpacity)
    {
        float opacity = baseOpacity;

        if (!replay.keyframes.shadowOpacity.isEmpty())
        {
            opacity *= Math.max(0F, Math.min(1F, replay.keyframes.shadowOpacity.interpolate(tick)));
        }

        for (Replay group : ancestors(replay))
        {
            if (!group.keyframes.shadowOpacity.isEmpty())
            {
                float time = GroupCombine.groupTime(group.looping.get(), tick);
                float value = Math.max(0F, Math.min(1F, group.keyframes.shadowOpacity.interpolate(time)));

                opacity *= value;
            }
        }

        return opacity;
    }

    /** Puts the other tracks of the groups on the form: a color is multiplied, anything else replaces the value. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void applyOverrides(Replay replay, Form form, float tick)
    {
        if (form == null)
        {
            return;
        }

        List<Replay> groups = ancestors(replay);

        resetOverridden(replay, form, groups);

        for (Replay group : groups)
        {
            float time = GroupCombine.groupTime(group.looping.get(), tick);

            for (BaseValue value : group.properties.getAll())
            {
                if (!(value instanceof KeyframeChannel channel) || channel.isEmpty() || !GroupCombine.isOverride(channel.getId()))
                {
                    continue;
                }

                BaseValueBasic property = FormUtils.getProperty(form, channel.getId());
                Object groupValue = property == null ? null : channel.interpolate(time);

                if (groupValue == null)
                {
                    continue;
                }

                Object own = property.get();

                if (own instanceof Color color && groupValue instanceof Color other)
                {
                    Color product = color.copy();

                    product.mul(other);
                    property.setRuntimeValue(product);
                }
                else if (own == null || own.getClass().isInstance(groupValue))
                {
                    property.setRuntimeValue(groupValue);
                }
            }
        }
    }

    /**
     * What a group puts on a form is a runtime value, never the value the form is saved with. The
     * runtime value a group left in the last frame is dropped before this one is made, for the
     * properties the replay does not animate itself (its own tracks set theirs every frame), so
     * a color is not multiplied again each frame and a value does not outlive its group.
     */
    @SuppressWarnings("rawtypes")
    private static void resetOverridden(Replay replay, Form form, List<Replay> groups)
    {
        for (Replay group : groups)
        {
            for (BaseValue value : group.properties.getAll())
            {
                if (!(value instanceof KeyframeChannel channel) || channel.isEmpty() || !GroupCombine.isOverride(channel.getId()))
                {
                    continue;
                }

                BaseValue own = replay.properties.get(channel.getId());

                if (own instanceof KeyframeChannel<?> ownChannel && !ownChannel.isEmpty())
                {
                    continue;
                }

                BaseValueBasic property = FormUtils.getProperty(form, channel.getId());

                if (property != null)
                {
                    property.setRuntimeValue(null);
                }
            }
        }
    }

    private static KeyframeChannel<?> channel(Replay group, String key)
    {
        BaseValue value = group.properties.get(key);

        return value instanceof KeyframeChannel<?> channel && !channel.isEmpty() ? channel : null;
    }
}
