package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.modifiers.types.variables.VariableNames;

import java.util.Collection;

/**
 * Name rules for the tracks of the variables timeline. A name is a plain
 * identifier (letters, digits and underscores, not starting with a digit), the
 * last segment of {@code bbs.local.<name>} / {@code bbs.global.<name>}, and is
 * unique in the store that owns the track. Names are case-sensitive, as formulas
 * are. Zero-UI.
 */
public final class VariableTrackNames
{
    public enum Result
    {
        OK,
        EMPTY,
        /** Not an identifier (spaces, dots, accents, a leading digit...). */
        INVALID,
        /** Another track of the same store has this name. */
        DUPLICATE
    }

    private VariableTrackNames()
    {
    }

    /**
     * @param others the names of the other tracks of the same store
     */
    public static Result check(String name, Collection<String> others)
    {
        if (name == null || name.isEmpty())
        {
            return Result.EMPTY;
        }

        if (!VariableNames.isIdentifier(name))
        {
            return Result.INVALID;
        }

        if (others != null && others.contains(name))
        {
            return Result.DUPLICATE;
        }

        return Result.OK;
    }
}
