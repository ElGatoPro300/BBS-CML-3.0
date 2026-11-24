package mchorse.bbs_mod.modifiers.folders;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;

import java.util.ArrayList;
import java.util.List;

/**
 * Writes an evaluation order into the two stacks that make it: the form stack (reordered) and the context stack (reordered, and its
 * modifiers re-anchored to the form modifiers around them, as the timeline drag does), so every modifier keeps its owner (A1 of the
 * order-anchors series) and the merged order comes out as asked. The lock rules are not applied here. A stack may be {@code null}
 * (a body-part region has no context stack). Zero-UI.
 */
final class ModifierOrderWriter
{
    private final ModifierStack form;
    private final ModifierStack context;

    ModifierOrderWriter(ModifierStack form, ModifierStack context)
    {
        this.form = form;
        this.context = context;
    }

    /** The modifiers in the order they run now. */
    List<Modifier> order()
    {
        return ModifierEvaluationOrder.merge(this.copy(this.form), this.copy(this.context));
    }

    /**
     * Makes {@code desired} the order of the modifiers.
     *
     * @return whether anything changed
     */
    boolean write(List<Modifier> desired)
    {
        List<Modifier> before = this.order();
        List<Modifier> newForm = new ArrayList<>();
        List<Modifier> newContext = new ArrayList<>();

        for (Modifier modifier : desired)
        {
            (this.isForm(modifier) ? newForm : newContext).add(modifier);
        }

        boolean changed = false;

        if (this.form != null)
        {
            this.appendMissing(newForm, this.form);
            changed |= this.form.reorder(newForm);
        }

        if (this.context != null)
        {
            for (int i = 0; i < desired.size(); i++)
            {
                if (!this.isForm(desired.get(i)))
                {
                    changed |= this.reanchor(before, desired, i);
                }
            }

            this.appendMissing(newContext, this.context);
            changed |= this.context.reorder(newContext);
        }

        return changed;
    }

    boolean isForm(Modifier modifier)
    {
        return this.contains(this.form, modifier);
    }

    private boolean reanchor(List<Modifier> before, List<Modifier> desired, int index)
    {
        Modifier modifier = desired.get(index);
        String next = this.neighbour(desired, index, 1);
        String previous = this.neighbour(desired, index, -1);
        int old = this.identityIndex(before, modifier);

        /* Its form neighbours did not change: the anchors it has still put it there */
        if (old >= 0 && next.equals(this.neighbour(before, old, 1)) && previous.equals(this.neighbour(before, old, -1)))
        {
            return false;
        }

        boolean changed = false;

        if (!next.equals(modifier.runsBefore.get()))
        {
            modifier.runsBefore.set(next);
            changed = true;
        }

        if (!previous.equals(modifier.runsAfter.get()))
        {
            modifier.runsAfter.set(previous);
            changed = true;
        }

        return changed;
    }

    /** Instance id of the nearest form modifier below ({@code step} 1) or above (-1), or an empty text. */
    private String neighbour(List<Modifier> list, int index, int step)
    {
        for (int i = index + step; i >= 0 && i < list.size(); i += step)
        {
            if (this.isForm(list.get(i)))
            {
                return list.get(i).instanceId.get();
            }
        }

        return "";
    }

    /** A modifier of the stack the order does not mention (a context copy of a form modifier is not in the merged order) stays last. */
    private void appendMissing(List<Modifier> order, ModifierStack stack)
    {
        for (Modifier modifier : this.copy(stack))
        {
            if (this.identityIndex(order, modifier) < 0)
            {
                order.add(modifier);
            }
        }
    }

    private List<Modifier> copy(ModifierStack stack)
    {
        return stack == null ? new ArrayList<>() : new ArrayList<>(stack.getAllTyped());
    }

    private boolean contains(ModifierStack stack, Modifier modifier)
    {
        return stack != null && this.identityIndex(stack.getAllTyped(), modifier) >= 0;
    }

    private int identityIndex(List<Modifier> list, Modifier modifier)
    {
        for (int i = 0; i < list.size(); i++)
        {
            if (list.get(i) == modifier)
            {
                return i;
            }
        }

        return -1;
    }
}
