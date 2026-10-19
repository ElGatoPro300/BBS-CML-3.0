package mchorse.bbs_mod.modifiers.trail;

import java.util.List;

/**
 * Where a frozen copy sits while it is alive (the {@code anchor} instance
 * variable; the value is the option index).
 */
public enum TrailAnchor
{
    /** Stays at the place and pose where it was taken (default). */
    WORLD("world"),
    /** Keeps the pose it had, but moves with the form's position. */
    FOLLOW_POSITION("follow_position"),
    /** Moves with the form completely (position and rotation), keeping only the captured pose. */
    FOLLOW_ALL("follow_all");

    public static final List<String> OPTIONS = List.of(WORLD.id, FOLLOW_POSITION.id, FOLLOW_ALL.id);

    public final String id;

    TrailAnchor(String id)
    {
        this.id = id;
    }

    public static TrailAnchor fromIndex(int index)
    {
        TrailAnchor[] all = values();

        return all[Math.max(0, Math.min(all.length - 1, index))];
    }
}
