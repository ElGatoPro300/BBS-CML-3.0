package mchorse.bbs_mod.film.groups;

import java.util.List;
import java.util.Set;

/**
 * The rules that decide how a value of a group reaches the replays inside it. Plain maths and
 * names, no game classes.
 */
public final class GroupCombine
{
    /** The tracks of a group that gate its members: both must be on for a member to be shown. */
    private static final Set<String> GATES = Set.of("visible", "render");

    /** Shadow channels exposed on group timelines and merged onto member shadows. */
    public static final List<String> SHADOW_CHANNELS = List.of("shadow_size", "shadow_size_z", "shadow_opacity", "shadow_offset_x", "shadow_offset_y", "shadow_offset_z");

    private GroupCombine()
    {}

    /** Whether a track of a group only decides if the members are shown. */
    public static boolean isGate(String key)
    {
        return GATES.contains(key);
    }

    /** Whether a track of a group is a transform the members inherit ({@code transform}, {@code transform_overlay}, {@code transform_overlay0..N}). */
    public static boolean isParentTransform(String key)
    {
        return key != null && (key.equals("transform") || key.startsWith("transform_overlay"));
    }

    /** Whether a track of a group is a shadow channel applied to member shadows. */
    public static boolean isShadowChannel(String key)
    {
        return key != null && SHADOW_CHANNELS.contains(key);
    }

    /** Whether a track of a group is neither a gate nor a parent transform: it is put on the members' own value (a color is multiplied). */
    public static boolean isOverride(String key)
    {
        return key != null && !key.isEmpty() && !key.contains("/") && !isGate(key) && !isParentTransform(key) && !isShadowChannel(key);
    }

    /** The time of a group for a time of its member: the group loops on its own length. */
    public static float groupTime(int looping, float tick)
    {
        return looping > 0 ? tick % looping : tick;
    }
}
