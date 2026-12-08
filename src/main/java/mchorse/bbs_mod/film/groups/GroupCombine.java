package mchorse.bbs_mod.film.groups;

import java.util.Set;

/**
 * The rules that decide how a value of a group reaches the replays inside it. Plain maths and
 * names, no game classes.
 */
public final class GroupCombine
{
    /** The tracks of a group that gate its members: both must be on for a member to be shown. */
    private static final Set<String> GATES = Set.of("visible", "render");

    /** The tracks of a group that act as a parent transform of its members. */
    private static final Set<String> PARENT_TRANSFORMS = Set.of("transform", "transform_overlay");

    private GroupCombine()
    {}

    /** Whether a track of a group only decides if the members are shown. */
    public static boolean isGate(String key)
    {
        return GATES.contains(key);
    }

    /** Whether a track of a group is a transform the members inherit. */
    public static boolean isParentTransform(String key)
    {
        return PARENT_TRANSFORMS.contains(key);
    }

    /** Whether a track of a group is neither of those: it is put on the members' own value (a color is multiplied). */
    public static boolean isOverride(String key)
    {
        return !key.isEmpty() && !key.contains("/") && !isGate(key) && !isParentTransform(key);
    }

    /** The time of a group for a time of its member: the group loops on its own length. */
    public static float groupTime(int looping, float tick)
    {
        return looping > 0 ? tick % looping : tick;
    }
}
