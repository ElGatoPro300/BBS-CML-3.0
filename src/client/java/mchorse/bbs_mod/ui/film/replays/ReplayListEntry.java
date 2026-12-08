package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;

/**
 * Row in {@link UIReplayList}: category header (expand/collapse), the header of a replay group, or a replay.
 */
public final class ReplayListEntry
{
    public enum Kind
    {
        FOLDER,
        GROUP,
        REPLAY
    }

    public final Kind kind;
    public final String folderName;
    public final String categoryName;
    public final int count;
    public final Replay replay;
    /** Horizontal inset for replay rows under a category header. */
    public final int indent;
    /** For a group row: the path its members hold (see GroupPaths); empty for the other rows. */
    public final String groupPath;

    private ReplayListEntry(Kind kind, String folderName, String categoryName, int count, Replay replay, int indent, String groupPath)
    {
        this.kind = kind;
        this.folderName = folderName == null ? "" : folderName;
        this.categoryName = categoryName == null ? "" : categoryName;
        this.count = count;
        this.replay = replay;
        this.indent = indent;
        this.groupPath = groupPath == null ? "" : groupPath;
    }

    public static ReplayListEntry folder(String name)
    {
        return folder(name, 0);
    }

    public static ReplayListEntry folder(String name, int count)
    {
        return new ReplayListEntry(Kind.FOLDER, name, name, count, null, 0, "");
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
        return new ReplayListEntry(Kind.REPLAY, "", categoryName, 0, replay, indent, "");
    }

    /** The header row of a group: the group replay, how many replays it holds and the path of its members. */
    public static ReplayListEntry group(Replay group, int count, int indent, String categoryName, String groupPath)
    {
        return new ReplayListEntry(Kind.GROUP, "", categoryName, count, group, indent, groupPath);
    }

    public boolean isReplay()
    {
        return this.kind == Kind.REPLAY;
    }

    public boolean isFolder()
    {
        return this.kind == Kind.FOLDER;
    }

    public boolean isGroup()
    {
        return this.kind == Kind.GROUP;
    }
}
