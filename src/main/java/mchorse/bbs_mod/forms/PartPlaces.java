package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the body parts of a form are at a moment, by the id each one keeps wherever it goes.
 *
 * @param uid   empty for the form itself
 * @param parts in their order
 */
public record PartPlaces(String uid, List<PartPlaces> parts)
{
    public static PartPlaces of(Form form)
    {
        return of("", form);
    }

    private static PartPlaces of(String uid, Form form)
    {
        List<PartPlaces> parts = new ArrayList<>();

        if (form != null)
        {
            for (BodyPart part : form.parts.getAllTyped())
            {
                parts.add(of(part.getUid(), part.getForm()));
            }
        }

        return new PartPlaces(uid, parts);
    }

    /** @return the part that a piece of a path goes to, or {@code null} when it is not one */
    PartPlaces find(String segment)
    {
        for (int i = 0; i < this.parts.size(); i++)
        {
            if (segment.equals(String.valueOf(i)))
            {
                return this.parts.get(i);
            }
        }

        return null;
    }

    /** @return where the part with that id is, or -1 */
    int indexOf(String uid)
    {
        for (int i = 0; i < this.parts.size(); i++)
        {
            if (this.parts.get(i).uid().equals(uid))
            {
                return i;
            }
        }

        return -1;
    }

    /** Whether some part of this one is still there: when none is, another form took its place. */
    boolean goesOnIn(PartPlaces other)
    {
        return this.parts.stream().anyMatch((part) -> other.indexOf(part.uid()) >= 0);
    }
}
