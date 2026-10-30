package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.l10n.keys.IKey;

import java.util.List;
import java.util.function.Supplier;

/**
 * One row of the target picker of a rule: a group that opens onto more rows (a modifier, its limbs, a limb, its bindings) or a
 * leaf that is a target and does something when it is picked. The children of a group are built when it is opened, so a rig
 * with many bones costs nothing until its list is looked at.
 */
public final class RuleTargetNode
{
    private final String id;
    private final Supplier<IKey> label;
    private final Supplier<List<RuleTargetNode>> children;
    private final Runnable pick;

    private RuleTargetNode(String id, Supplier<IKey> label, Supplier<List<RuleTargetNode>> children, Runnable pick)
    {
        this.id = id;
        this.label = label;
        this.children = children;
        this.pick = pick;
    }

    public static RuleTargetNode group(String id, Supplier<IKey> label, Supplier<List<RuleTargetNode>> children)
    {
        return new RuleTargetNode(id, label, children, null);
    }

    public static RuleTargetNode leaf(String id, Supplier<IKey> label, Runnable pick)
    {
        return new RuleTargetNode(id, label, null, pick);
    }

    /** A stable path: the same row has the same id every time the picker is built, so its open or closed state can be kept. */
    public String id()
    {
        return this.id;
    }

    /** The name of the row; it is worked out when the row is drawn or searched, not when the tree is built. */
    public IKey label()
    {
        return this.label.get();
    }

    public boolean isGroup()
    {
        return this.children != null;
    }

    public List<RuleTargetNode> children()
    {
        return this.children == null ? List.of() : this.children.get();
    }

    public void pick()
    {
        if (this.pick != null)
        {
            this.pick.run();
        }
    }
}
