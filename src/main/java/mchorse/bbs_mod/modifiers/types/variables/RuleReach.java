package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.ArrayList;
import java.util.List;

/**
 * How far a Variables modifier goes in a tree of forms: its rules, and the variables it publishes, are for the form whose list it is in and for all the
 * body parts that hang from it. What is over that form, or in another body part, is out of its reach, as it is also worked out without that form, and it
 * would not be the same each time. The ones of a film, an animation state and a clip are over the whole tree. Zero-UI.
 */
public final class RuleReach
{
    private RuleReach()
    {}

    public static boolean reaches(Modifier from, Modifier to)
    {
        Form part = partOf(from);

        if (part == null)
        {
            return true;
        }

        for (Form at = partOf(to); at != null; at = at.getParentForm())
        {
            if (at == part)
            {
                return true;
            }
        }

        return false;
    }

    /** @return the ones of a list that a modifier reaches, in the same order */
    public static List<Modifier> of(Modifier from, List<Modifier> modifiers)
    {
        return modifiers.stream().filter((modifier) -> reaches(from, modifier)).toList();
    }

    /** @return the modifiers of the forms that one hangs from, the outermost first */
    public static List<Modifier> above(Form form)
    {
        List<Modifier> above = new ArrayList<>();

        for (Form at = form == null ? null : form.getParentForm(); at != null; at = at.getParentForm())
        {
            above.addAll(0, at.modifiers.getAllTyped());
        }

        return above;
    }

    /** The body part whose own list a modifier is in, or {@code null} when it is over the whole tree. */
    private static Form partOf(Modifier modifier)
    {
        return modifier.getParent() instanceof ModifierStack stack && stack.getParent() instanceof Form form && form.modifiers == stack && form.getParent() instanceof BodyPart ? form : null;
    }
}
