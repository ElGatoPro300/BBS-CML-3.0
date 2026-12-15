package mchorse.bbs_mod.film.groups;

import mchorse.bbs_mod.film.replays.Replay;

import java.util.ArrayList;
import java.util.List;

/** Reads the groups of a film from its replays. */
public final class ReplayGroups
{
    private ReplayGroups()
    {}

    /** The tree of the replays, in their order. */
    public static GroupTree tree(List<Replay> replays)
    {
        List<GroupTree.Node> nodes = new ArrayList<>();

        for (Replay replay : replays)
        {
            nodes.add(new GroupTree.Node(replay.uid.get(), replay.isGroup.get(), replay.group.get()));
        }

        return new GroupTree(nodes);
    }
}
