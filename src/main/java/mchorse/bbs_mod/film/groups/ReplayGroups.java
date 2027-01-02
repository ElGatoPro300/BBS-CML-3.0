package mchorse.bbs_mod.film.groups;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;

/** Reads the groups of a film from its replays. */
public final class ReplayGroups
{
    private ReplayGroups()
    {}

    /**
     * Whether the replay takes part in the film: it is enabled, and so is every group it is in. A replay of a group that
     * is switched off does nothing, neither shown nor in its action clips.
     */
    public static boolean isEnabled(Replay replay)
    {
        if (!replay.enabled.get())
        {
            return false;
        }

        for (Replay group : ancestors(replay))
        {
            if (!group.enabled.get())
            {
                return false;
            }
        }

        return true;
    }

    /** The groups the replay is in, outermost first; empty for a replay at the root. */
    public static List<Replay> ancestors(Replay replay)
    {
        List<Replay> groups = new ArrayList<>();

        if (replay == null || replay.group.get().isEmpty() || !(replay.getParent() instanceof Replays replays))
        {
            return groups;
        }

        List<String> ids = GroupPaths.ids(replay.group.get());
        Map<String, Replay> found = new HashMap<>();

        /* One pass over the film, not one per group of the path */
        for (Replay candidate : replays.getList())
        {
            if (found.size() < ids.size() && candidate.isGroup.get() && ids.contains(candidate.uid.get()))
            {
                found.putIfAbsent(candidate.uid.get(), candidate);
            }
        }

        for (String id : ids)
        {
            Replay group = found.get(id);

            if (group != null)
            {
                groups.add(group);
            }
        }

        return groups;
    }

    /**
     * Goes through the transforms the groups have at a time of their member, outermost first: each one is the parent of what comes next.
     *
     * @param groups {@link #ancestors}
     */
    public static void eachTransform(List<Replay> groups, float tick, Consumer<Transform> consumer)
    {
        for (Replay group : groups)
        {
            float time = GroupCombine.groupTime(group.looping.get(), tick);

            for (BaseValue value : group.properties.getAll())
            {
                if (value instanceof KeyframeChannel<?> channel && !channel.isEmpty() && GroupCombine.isParentTransform(channel.getId())
                    && channel.interpolate(time) instanceof Transform transform && !transform.isDefault())
                {
                    consumer.accept(transform);
                }
            }
        }
    }

    /** The transforms of the groups of a replay as one matrix, at any time of the replay; {@code null} for one that is in none. */
    public static DoubleFunction<Matrix4f> getTransform(Replay replay)
    {
        List<Replay> groups = ancestors(replay);

        return groups.isEmpty() ? null : (time) ->
        {
            Matrix4f matrix = new Matrix4f();

            eachTransform(groups, (float) time, (transform) -> transform.setupMatrix(matrix));

            return matrix;
        };
    }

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
