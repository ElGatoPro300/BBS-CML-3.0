package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;

import java.util.ArrayList;
import java.util.List;

/**
 * The body parts that open a hole in the model they hang from (see {@link BodyPart#hole}). A hole only leaves its depth, slightly in front of
 * the surface: what was drawn before it stays, and the surface of the model, drawn after it, is left out there. So the body parts of a model
 * with holes are drawn before the model, and the holes after the other ones.
 */
public final class BodyPartHoles
{
    private BodyPartHoles()
    {}

    /** @return whether the form is the one of a body part that opens a hole */
    public static boolean isHole(Form form)
    {
        return form.getParent() instanceof BodyPart part && part.hole.get();
    }

    /** @return whether something that hangs from the form opens a hole, or the form is a hole itself, so its body parts go first */
    public static boolean drawsPartsFirst(Form form)
    {
        return !form.parts.getAllTyped().isEmpty() && (isHole(form) || hasHoles(form));
    }

    private static boolean hasHoles(Form form)
    {
        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null && (part.hole.get() || hasHoles(part.getForm())))
            {
                return true;
            }
        }

        return false;
    }

    /** @return the body parts of the form in the order they are drawn: as they are listed, with the holes at the end */
    static List<BodyPart> inDrawOrder(Form form)
    {
        List<BodyPart> parts = form.parts.getAllTyped();
        List<BodyPart> holes = new ArrayList<>();

        for (BodyPart part : parts)
        {
            if (part.hole.get())
            {
                holes.add(part);
            }
        }

        if (holes.isEmpty())
        {
            return parts;
        }

        List<BodyPart> ordered = new ArrayList<>(parts);

        ordered.removeAll(holes);
        ordered.addAll(holes);

        return ordered;
    }
}
