package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;

/**
 * Row in {@link UIReplayList}: either a unified group header or a replay row.
 */
public final class ReplayListEntry
{
    public enum Kind
    {
        GROUP,
        REPLAY
    }

    private static final int[] EMPTY_GUIDES = new int[0];

    public final Kind kind;
    public final int count;
    public final Replay replay;
    /** Horizontal inset for nested rows (depth * 12px). */
    public final int indent;
    /** For a group row: the path its members hold (see GroupPaths); empty for replay rows. */
    public final String groupPath;
    /** Ancestor group accent colors from outermost to innermost (length = nesting depth). */
    public final int[] guideColors;
    /** True when any ancestor group is disabled, so member rows render dimmed. */
    public final boolean parentDisabled;

    private ReplayListEntry(Kind kind, int count, Replay replay, int indent, String groupPath, int[] guideColors, boolean parentDisabled)
    {
        this.kind = kind;
        this.count = count;
        this.replay = replay;
        this.indent = indent;
        this.groupPath = groupPath == null ? "" : groupPath;
        this.guideColors = guideColors == null ? EMPTY_GUIDES : guideColors;
        this.parentDisabled = parentDisabled;
    }

    public static ReplayListEntry replay(Replay replay)
    {
        return replay(replay, 0, EMPTY_GUIDES, false);
    }

    public static ReplayListEntry replay(Replay replay, int indent, int[] guideColors, boolean parentDisabled)
    {
        return new ReplayListEntry(Kind.REPLAY, 0, replay, indent, "", guideColors, parentDisabled);
    }

    /** The header row of a group: the group replay, member count, nesting indent, path, and ancestor guides. */
    public static ReplayListEntry group(Replay group, int count, int indent, String groupPath, int[] guideColors, boolean parentDisabled)
    {
        return new ReplayListEntry(Kind.GROUP, count, group, indent, groupPath, guideColors, parentDisabled);
    }

    public boolean isReplay()
    {
        return this.kind == Kind.REPLAY;
    }

    public boolean isGroup()
    {
        return this.kind == Kind.GROUP;
    }
}
