package mchorse.bbs_mod.film.groups;

import java.util.ArrayList;
import java.util.List;

/**
 * Which tracks a group offers: the properties that every form inside it has. A group can hold
 * forms of different types, so only a property that is in all of them, with the same kind of
 * value, can be animated for all of them at once.
 */
public final class GroupTrackSet
{
    /** A property of a form: its path and the kind of value it holds (compared with {@code equals}). */
    public record Property(String path, Object type)
    {}

    private GroupTrackSet()
    {}

    /** The properties that are in every form, in the order of the first one; none when there are no forms. */
    public static List<Property> common(List<List<Property>> forms)
    {
        List<Property> output = new ArrayList<>();

        if (forms.isEmpty())
        {
            return output;
        }

        for (Property property : forms.get(0))
        {
            boolean everywhere = true;

            for (int i = 1; i < forms.size() && everywhere; i++)
            {
                everywhere = forms.get(i).contains(property);
            }

            if (everywhere && !output.contains(property))
            {
                output.add(property);
            }
        }

        return output;
    }
}
