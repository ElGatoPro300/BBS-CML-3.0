package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Merges the form stack and a context stack into the order modifiers run.
 * A context modifier is placed by its anchors: right before the form modifier
 * named by {@code runsBefore}; else right after the one named by
 * {@code runsAfter}; else after every form modifier. Context modifiers that
 * share a slot keep context-stack order. With no anchors the result is the form
 * stack followed by the context stack. Zero-UI.
 */
public final class ModifierEvaluationOrder
{
    private ModifierEvaluationOrder()
    {
    }

    public static List<Modifier> merge(ModifierStack formStack, ModifierStack contextStack)
    {
        return merge(
            formStack == null ? null : formStack.getList(),
            contextStack == null ? null : contextStack.getList()
        );
    }

    public static List<Modifier> merge(List<Modifier> form, List<Modifier> context)
    {
        List<Modifier> result = new ArrayList<>();
        int formSize = form == null ? 0 : form.size();
        List<List<Modifier>> slots = new ArrayList<>();

        for (int i = 0; i <= formSize; i++)
        {
            slots.add(new ArrayList<>());
        }

        if (context != null)
        {
            for (Modifier modifier : context)
            {
                if (modifier == null || indexOf(form, modifier.instanceId.get()) >= 0)
                {
                    /* The form copy of the same instance already runs. */
                    continue;
                }

                slots.get(slotOf(form, modifier)).add(modifier);
            }
        }

        for (int i = 0; i <= formSize; i++)
        {
            result.addAll(slots.get(i));

            if (i < formSize)
            {
                result.add(form.get(i));
            }
        }

        return result;
    }

    /** Index of the form modifier the context modifier runs before (form size = at the end). */
    private static int slotOf(List<Modifier> form, Modifier modifier)
    {
        int before = indexOf(form, modifier.runsBefore.get());

        if (before >= 0)
        {
            return before;
        }

        int after = indexOf(form, modifier.runsAfter.get());

        return after >= 0 ? after + 1 : (form == null ? 0 : form.size());
    }

    private static int indexOf(List<Modifier> form, String instanceId)
    {
        if (form == null || instanceId == null || instanceId.isEmpty())
        {
            return -1;
        }

        for (int i = 0; i < form.size(); i++)
        {
            if (instanceId.equals(form.get(i).instanceId.get()))
            {
                return i;
            }
        }

        return -1;
    }
}
