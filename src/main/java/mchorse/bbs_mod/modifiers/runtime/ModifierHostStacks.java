package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The stacks of modifiers that reach a form, in the order they run: the ones of its ancestors (outermost first), its own, and the context stack of
 * the host (a film replay, an animation state). The context stack is owned by the root form of the tree: its anchored modifiers interleave with
 * the stack of the root ({@link ModifierEvaluationOrder}) and the rest run last. It is the only place that knows this order. Zero-UI.
 */
final class ModifierHostStacks
{
    private final Form form;
    private final ModifierHostChain chain;
    private final ModifierEvaluationOrder.Split split;

    static ModifierHostStacks of(Form form, ModifierStack contextModifiers)
    {
        return new ModifierHostStacks(form, contextModifiers);
    }

    private ModifierHostStacks(Form form, ModifierStack contextModifiers)
    {
        this.form = form;
        this.chain = form.modifierPlayback.hostChain(form);
        this.split = ModifierEvaluationOrder.split(
            this.owner().modifiers.getAllTyped(), contextModifiers == null ? null : contextModifiers.getAllTyped()
        );
    }

    /** The root form of the tree. */
    Form owner()
    {
        return this.chain.depth() == 0 ? this.form : this.chain.ancestor(0);
    }

    int size()
    {
        return this.chain.depth() + 2;
    }

    /** The modifiers of a stack: the root with what is anchored to it, the other ancestors, the form, and the rest of the context stack. */
    List<Modifier> get(int index)
    {
        int depth = this.chain.depth();

        if (index == 0)
        {
            return this.split.head();
        }

        return index > depth ? this.split.tail() : (index == depth ? this.form : this.chain.ancestor(index)).modifiers.getAllTyped();
    }

    /**
     * Every modifier that the rules of the form are worked out with: the ones of the root and of the context stack, and then the ones of what it hangs
     * from and its own. The closest rule has the last word. It is the order the copies of a body part have ({@code CopySource}).
     */
    List<Modifier> ruled()
    {
        List<Modifier> ruled = new ArrayList<>(this.split.head());

        ruled.addAll(this.split.tail());

        for (int i = 1; i <= this.chain.depth(); i++)
        {
            ruled.addAll(this.get(i));
        }

        return ruled;
    }

    /** Where the form is, seen from the owner of a stack. */
    ModifierStackPlace place(int index)
    {
        int from = this.level(index);

        return new ModifierStackPlace(this.chain.prefixFrom(from), this.chain.uidPathFrom(from), this.crossesFramebuffer(from));
    }

    /** Whether some modifier of the stacks is one of the asked, on or off. */
    boolean contain(Predicate<Modifier> relevant)
    {
        for (int i = 0; i < this.size(); i++)
        {
            for (Modifier modifier : this.get(i))
            {
                if (relevant.test(modifier))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** What changes the time of the form and of its modifiers; nothing is allocated when no modifier of the stacks does (the common case). */
    ModifierTimeline timeline(ModifierKeyframeContext context, ModifierKeyframeMaps maps)
    {
        boolean changes = false;

        for (int i = 0; i < this.size() && !changes; i++)
        {
            changes = ModifierTimeline.has(this.get(i));
        }

        if (!changes)
        {
            return ModifierTimeline.NONE;
        }

        List<Modifier> order = new ArrayList<>();
        List<String> prefixes = this.chain.depth() == 0 ? null : new ArrayList<>();

        for (int i = 0; i < this.size(); i++)
        {
            for (Modifier modifier : this.get(i))
            {
                order.add(modifier);

                if (prefixes != null)
                {
                    prefixes.add(this.chain.prefixFrom(this.level(i)));
                }
            }
        }

        return new ModifierTimeline(order, prefixes, context, maps);
    }

    /** The place of the owner of a stack in the chain: the context stack belongs to the root. */
    private int level(int index)
    {
        return index > this.chain.depth() ? 0 : index;
    }

    /** @return whether a framebuffer form is among the ancestors from this one down to the form: what lies below it is drawn into its own target */
    private boolean crossesFramebuffer(int from)
    {
        for (int i = from; i < this.chain.depth(); i++)
        {
            if (this.chain.ancestor(i) instanceof FramebufferForm)
            {
                return true;
            }
        }

        return false;
    }
}
