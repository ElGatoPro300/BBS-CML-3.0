package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.Form;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What depends on what among the constraints of a tree whose targets are in the same tree: a target that hangs from something another one moves is only
 * known once that one is done, and one that hangs from what its own constraint moves is never known. Pure Java.
 */
public final class ConstraintGraph
{
    private final Map<ConstraintNode, List<ConstraintNode>> before = new HashMap<>();
    private final Set<ConstraintNode> cycles = new HashSet<>();

    /**
     * @param nodes   all the constraints of the tree
     * @param parents the bones above a bone
     */
    public ConstraintGraph(Form root, List<ConstraintNode> nodes, ConstraintMember.BoneParents parents)
    {
        for (ConstraintNode node : nodes)
        {
            List<ConstraintNode> before = new ArrayList<>();

            if (node.constraint().isOwn())
            {
                Set<String> above = new HashSet<>(ConstraintMember.getCarriers(root, node.constraint().member(), parents));

                nodes.stream().filter((other) -> other.problem() == null && above.contains(other.top(parents))).forEach(before::add);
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

    private int getDepth(ConstraintNode node, Predicate<ConstraintNode> posed)
    {
        if (!node.constraint().isOwn() || this.cycles.contains(node))
        {
            return 0;
        }

        return (posed.test(node) ? 1 : 0) + this.before.get(node).stream().mapToInt((other) -> this.getDepth(other, posed)).max().orElse(0);
    }

    public boolean isCycle(ConstraintNode node)
    {
        return this.cycles.contains(node);
    }

    /**
     * How many times the tree has to be posed until every target is where it ends.
     *
     * @param posed the ones whose target is only known once the tree is posed
     */
    public int getDepth(Predicate<ConstraintNode> posed)
    {
        return this.before.keySet().stream().mapToInt((node) -> this.getDepth(node, posed)).max().orElse(0);
    }
}
