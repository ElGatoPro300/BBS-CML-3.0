package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Which side of a Trail a modifier stands on. The ones above it shape the
 * source and are part of every copy; the ones below it act on the generated
 * result as a whole (the group frame). {@link TrailTiming} decides the time
 * each side is evaluated at; this decides where a transform is applied.
 * Zero-UI.
 */
public final class TrailPhases
{
    private TrailPhases()
    {
    }

    /**
     * @param ordered the modifiers in evaluation order
     * @return the modifiers placed after {@code trail} (identity set), or an empty set when the Trail is not in the list
     */
    public static Set<Modifier> resultSide(List<Modifier> ordered, Modifier trail)
    {
        Set<Modifier> set = Collections.newSetFromMap(new IdentityHashMap<>());
        int from = -1;

        for (int i = 0; i < ordered.size(); i++)
        {
            if (ordered.get(i) == trail)
            {
                from = i;

                break;
            }
        }

        for (int i = from + 1; from >= 0 && i < ordered.size(); i++)
        {
            set.add(ordered.get(i));
        }

        return set;
    }

    /** Lets through the modifiers that are not on the result side. */
    public static Predicate<Modifier> sourceOnly(Set<Modifier> resultSide)
    {
        return modifier -> !resultSide.contains(modifier);
    }

    /** Lets through only the modifiers on the result side. */
    public static Predicate<Modifier> resultOnly(Set<Modifier> resultSide)
    {
        return resultSide::contains;
    }
}
