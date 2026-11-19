package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;

/**
 * Row in {@link UIReplayList}: category header (expand/collapse) or a replay.
 */
public final class ReplayListEntry
{
    public enum Kind
    {
        FOLDER,
        REPLAY
    }

    public final Kind kind;
    public final String folderName;
    public final String categoryName;
    public final int count;
    public final Replay replay;
    /** Horizontal inset for replay rows under a category header. */
    public final int indent;

    private ReplayListEntry(Kind kind, String folderName, String categoryName, int count, Replay replay, int indent)
    {
        this.kind = kind;
        this.folderName = folderName == null ? "" : folderName;
        this.categoryName = categoryName == null ? "" : categoryName;
        this.count = count;
        this.replay = replay;
        this.indent = indent;
    }

    public static ReplayListEntry folder(String name)
    {
        return folder(name, 0);
    }

    public static ReplayListEntry folder(String name, int count)
    {
        return new ReplayListEntry(Kind.FOLDER, name, name, count, null, 0);
    }

    public static ReplayListEntry replay(Replay replay)
    {
        return replay(replay, 0, "");
    }

    public static ReplayListEntry replay(Replay replay, int indent)
    {
        return replay(replay, indent, "");
    }

    public static ReplayListEntry replay(Replay replay, int indent, String categoryName)
    {
        return new ReplayListEntry(Kind.REPLAY, "", categoryName, 0, replay, indent);
    }

    public boolean isReplay()
    {
        return this.kind == Kind.REPLAY;
    }

    public boolean isFolder()
    {
        return this.kind == Kind.FOLDER;
    }
}
