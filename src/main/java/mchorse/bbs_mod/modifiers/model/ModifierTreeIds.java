package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;

import java.util.HashSet;
import java.util.Set;

/**
 * Keeps modifier instance ids unique across a whole form tree. Keyframes are
 * keyed by instance id, so two modifiers sharing one (a pasted or duplicated
 * body part) would share their animation.
 */
public final class ModifierTreeIds
{
    private ModifierTreeIds()
    {
    }

    /**
     * Renames the modifiers of {@code added} (and its nested forms) whose ids are
     * already used anywhere in the tree that contains {@code owner}.
     *
     * @param owner form that is about to receive {@code added} as a body part
     */
    public static void ensureUnique(Form owner, Form added)
    {
        if (owner == null || added == null)
        {
            return;
        }

        Form root = owner;

        while (root.getParentForm() != null)
        {
            root = root.getParentForm();
        }

        Set<String> used = new HashSet<>();

        collect(root, used);
        rename(added, used);
    }

    private static void collect(Form form, Set<String> used)
    {
        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            used.add(modifier.instanceId.get());
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collect(part.getForm(), used);
            }
        }
    }

    private static void rename(Form form, Set<String> used)
    {
        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            while (!used.add(modifier.instanceId.get()))
            {
                modifier.regenerateInstanceId();
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                rename(part.getForm(), used);
            }
        }
    }
}
