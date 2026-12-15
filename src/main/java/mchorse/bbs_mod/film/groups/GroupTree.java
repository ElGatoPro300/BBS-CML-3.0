package mchorse.bbs_mod.film.groups;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The tree the replay list shows, built from the replays in their order: each node is a replay
 * with its id, whether it is a group, and the path of groups it is in. A replay whose path leads
 * to no group (a deleted one, a loop) is shown at the root instead of being lost.
 */
public final class GroupTree
{
    /** A replay as the tree sees it. {@code id} is empty for a replay nothing refers to. */
    public record Node(String id, boolean group, String path)
    {
        public Node
        {
            id = id == null ? "" : id;
            path = path == null ? "" : path;
        }
    }

    /** One row of the flattened tree: the index of the replay and how deep it is. */
    public record Row(int index, int depth)
    {}

    private final List<Node> nodes;
    private final Map<String, Integer> groupByFullPath = new HashMap<>();
    private final Map<Integer, List<Integer>> children = new HashMap<>();
    private final List<Integer> roots = new ArrayList<>();
    private final int[] depths;
    private final int[] parents;

    public GroupTree(List<Node> nodes)
    {
        this.nodes = List.copyOf(nodes);
        this.depths = new int[nodes.size()];
        this.parents = new int[nodes.size()];

        this.index();
        this.link();
    }

    public int size()
    {
        return this.nodes.size();
    }

    /** The index of the group a replay is directly in, or -1 at the root. */
    public int parentOf(int index)
    {
        return this.parents[index];
    }

    public int depthOf(int index)
    {
        return this.depths[index];
    }

    /** The path members of this group hold: the group's own path followed by its id. */
    public String fullPath(int groupIndex)
    {
        Node node = this.nodes.get(groupIndex);

        return GroupPaths.child(node.path(), node.id());
    }

    /** The replays directly in a group, in list order. */
    public List<Integer> childrenOf(int groupIndex)
    {
        return this.children.getOrDefault(groupIndex, List.of());
    }

    /** Every replay below a group at any depth, groups included, in the order the list shows them. */
    public List<Integer> descendantsOf(int groupIndex)
    {
        List<Integer> output = new ArrayList<>();

        this.collect(groupIndex, output);

        return output;
    }

    /** The replays that are not groups below a group, at any depth. */
    public int memberCount(int groupIndex)
    {
        int count = 0;

        for (int index : this.descendantsOf(groupIndex))
        {
            if (!this.nodes.get(index).group())
            {
                count += 1;
            }
        }

        return count;
    }

    /** The rows of the list in tree order; the content of a group is left out when it is not expanded. */
    public List<Row> flatten(Predicate<String> expanded)
    {
        List<Row> rows = new ArrayList<>();

        for (int root : this.roots)
        {
            this.walk(root, expanded, rows);
        }

        return rows;
    }

    private void index()
    {
        for (int i = 0; i < this.nodes.size(); i++)
        {
            Node node = this.nodes.get(i);

            if (node.group() && !node.id().isEmpty())
            {
                this.groupByFullPath.putIfAbsent(GroupPaths.child(node.path(), node.id()), i);
            }
        }
    }

    private void link()
    {
        for (int i = 0; i < this.nodes.size(); i++)
        {
            Integer parent = this.groupByFullPath.get(this.nodes.get(i).path());

            this.parents[i] = parent == null || parent == i ? -1 : parent;

            if (this.parents[i] < 0)
            {
                this.roots.add(i);
            }
            else
            {
                this.children.computeIfAbsent(this.parents[i], (key) -> new ArrayList<>()).add(i);
            }
        }

        Set<Integer> seen = new HashSet<>();

        for (int root : new ArrayList<>(this.roots))
        {
            this.markDepth(root, 0, seen);
        }

        /* A loop of groups is never reached from a root: its first replay is shown at the root and the rest hang from it */
        for (int i = 0; i < this.nodes.size(); i++)
        {
            if (!seen.contains(i))
            {
                this.children.get(this.parents[i]).remove((Integer) i);
                this.parents[i] = -1;
                this.roots.add(i);
                this.markDepth(i, 0, seen);
            }
        }
    }

    private void markDepth(int index, int depth, Set<Integer> seen)
    {
        if (!seen.add(index))
        {
            return;
        }

        this.depths[index] = depth;

        for (int child : this.childrenOf(index))
        {
            this.markDepth(child, depth + 1, seen);
        }
    }

    private void walk(int index, Predicate<String> expanded, List<Row> rows)
    {
        rows.add(new Row(index, this.depths[index]));

        if (this.nodes.get(index).group() && expanded.test(this.fullPath(index)))
        {
            for (int child : this.childrenOf(index))
            {
                this.walk(child, expanded, rows);
            }
        }
    }

    private void collect(int index, List<Integer> output)
    {
        for (int child : this.childrenOf(index))
        {
            output.add(child);
            this.collect(child, output);
        }
    }
}
