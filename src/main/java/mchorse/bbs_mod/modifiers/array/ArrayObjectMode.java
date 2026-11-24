package mchorse.bbs_mod.modifiers.array;

import java.util.List;

/** What of the chosen replay is the offset object of an Array (the {@code object_mode} option is the index). */
public enum ArrayObjectMode
{
    /** The whole replay: its position and its turn. */
    FORM("form"),
    /** One limb or body part of the form of the replay, picked in its tree. */
    MEMBERS("members");

    public static final List<String> OPTIONS = List.of(FORM.id, MEMBERS.id);

    public final String id;

    ArrayObjectMode(String id)
    {
        this.id = id;
    }

    public static ArrayObjectMode fromIndex(int index)
    {
        ArrayObjectMode[] all = values();

        return all[Math.max(0, Math.min(all.length - 1, index))];
    }
}
