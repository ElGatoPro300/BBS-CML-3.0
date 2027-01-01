package mchorse.bbs_mod.modifiers.constraint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What depends on what among the constraints of a tree whose targets are in the same tree: a target that hangs from something another one moves is only
 * known once that one is done, and one that hangs from what its own constraint moves is never known. Pure Java.
 */
public final class ConstraintGraph
{
    private final Map<ConstraintNode, List<ConstraintNode>> before = new HashMap<>();
    private final Set<ConstraintNode> cycles = new HashSet<>();
    private final int depth;

    /**
     * @param nodes    all the constraints of the tree
     * @param carriers what takes a target with it ({@link ConstraintMember#getCarriers})
     */
    public ConstraintGraph(List<ConstraintNode> nodes, Function<String, List<String>> carriers)
    {
        for (ConstraintNode node : nodes)
        {
            List<ConstraintNode> before = new ArrayList<>();

            if (node.constraint().isOwn())
            {
                Set<String> above = new HashSet<>(carriers.apply(node.constraint().member()));

                nodes.stream().filter((other) -> other.problem() == null && above.contains(other.moved())).forEach(before::add);
            }

            this.before.put(node, before);
        }

        for (ConstraintNode node : nodes)
        {
            if (this.reaches(node, node, new HashSet<>()))
            {
                this.cycles.add(node);
            }
        }

        this.depth = nodes.stream().mapToInt(this::getDepth).max().orElse(0);
    }

    private boolean reaches(ConstraintNode from, ConstraintNode to, Set<ConstraintNode> seen)
    {
        for (ConstraintNode node : this.before.get(from))
        {
            if (node.equals(to) || seen.add(node) && this.reaches(node, to, seen))
            {
                return true;
            }
        }

        return false;
    }

    private int getDepth(ConstraintNode node)
    {
        if (!node.constraint().isOwn() || this.cycles.contains(node))
        {
            return 0;
        }

        return 1 + this.before.get(node).stream().mapToInt(this::getDepth).max().orElse(0);
    }

    public boolean isCycle(ConstraintNode node)
    {
        return this.cycles.contains(node);
    }

    /** How many times the tree has to be posed until every target is where it ends. */
    public int getDepth()
    {
        return this.depth;
    }
}
