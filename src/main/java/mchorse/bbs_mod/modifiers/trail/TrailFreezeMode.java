package mchorse.bbs_mod.modifiers.trail;

import java.util.List;

/**
 * What a frozen copy keeps of the instant it was left behind (the {@code freeze_mode} instance variable; the value is the option
 * index). Only a copy that is frozen at the instant it represents reads it: a copy that follows the form has one clock anyway.
 */
public enum TrailFreezeMode
{
    /** A photograph: position, pose and procedural animation stay at the instant the copy was left (default). */
    FULL("full"),
    /** The position stays where the copy was left, while the pose, the procedural animation, the IK and the physics run as the form's. */
    POSITION("position");

    public static final List<String> OPTIONS = List.of(FULL.id, POSITION.id);

    public final String id;

    TrailFreezeMode(String id)
    {
        this.id = id;
    }

    public static TrailFreezeMode fromIndex(int index)
    {
        TrailFreezeMode[] all = values();

        return all[Math.max(0, Math.min(all.length - 1, index))];
    }
}
