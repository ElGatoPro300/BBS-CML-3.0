package mchorse.bbs_mod.modifiers.trail;

import java.util.List;

/**
 * Where a frozen copy sits while it is alive (the {@code anchor} instance
 * variable; the value is the option index). The order is the one of the options
 * in the panel: {@link #FOLLOW_ROTATION} took the index 2 that the old "follow
 * all" had, with the same behaviour, so saved scenes look as they did.
 */
public enum TrailAnchor
{
    /** Stays at the place and pose where it was taken (default). */
    WORLD("world"),
    /** Keeps the pose it had, but moves with the form's position. */
    FOLLOW_POSITION("follow_position"),
    /** Moves with the position and the rotation of the form, keeping only the captured pose. */
    FOLLOW_ROTATION("follow_rotation"),
    /**
     * Stays in the world where it was left (as {@link #WORLD}) but is the form as it is now: its transform, the transforms of its body
     * parts, the poses of its limbs and the procedural animation run live.
     */
    FOLLOW_ALL("follow_all");

    public static final List<String> OPTIONS = List.of(WORLD.id, FOLLOW_POSITION.id, FOLLOW_ROTATION.id, FOLLOW_ALL.id);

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

    /** Whether the copy travels with the entity. */
    public boolean followsPosition()
    {
        return this == FOLLOW_POSITION || this == FOLLOW_ROTATION;
    }

    /** Whether the copy turns with the entity. */
    public boolean followsRotation()
    {
        return this == FOLLOW_ROTATION;
    }

    /** Whether the copy shows the form (transforms, limbs, body parts, animation) as it is now, wherever it was left. */
    public boolean isLive()
    {
        return this == FOLLOW_ALL;
    }
}
