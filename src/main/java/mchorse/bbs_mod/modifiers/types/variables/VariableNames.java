package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.math.ModifierMathBuilder;

import java.util.Collection;
import java.util.regex.Pattern;

/**
 * Name rules for declared variables and Variables modifiers. A name is a plain
 * identifier (letters, digits and underscores, not starting with a digit): the
 * variable is used as {@code var.<name>}. The UI turns the field red while the
 * result is not {@link Result#OK}. Zero-UI.
 */
public final class VariableNames
{
    public enum Result
    {
        OK,
        EMPTY,
        /** Not an identifier. */
        INVALID,
        /** Collides with a built-in such as {@code index} or {@code count}. */
        RESERVED,
        /** Another variable of the same modifier has this name. */
        DUPLICATE_LOCAL,
        /** A published variable elsewhere in the host stack has this name. */
        DUPLICATE_PUBLISHED
    }

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private VariableNames()
    {
    }

    public static boolean isIdentifier(String name)
    {
        return name != null && IDENTIFIER.matcher(name).matches();
    }

    /**
     * @param other     the other variable names of the same modifier
     * @param published names published by the other Variables modifiers of the host (and qualified names)
     * @param isPublished whether the variable being named is published (only then does a clash with {@code published} matter)
     */
    public static Result check(String name, Collection<String> other, Collection<String> published, boolean isPublished)
    {
        if (name == null || name.isEmpty())
        {
            return Result.EMPTY;
        }

        if (!isIdentifier(name))
        {
            return Result.INVALID;
        }

        if (ModifierMathBuilder.isBuiltIn("var." + name) || isBuiltInPrefix(name))
        {
            return Result.RESERVED;
        }

        if (other != null && other.contains(name))
        {
            return Result.DUPLICATE_LOCAL;
        }

        if (isPublished && published != null && published.contains(name))
        {
            return Result.DUPLICATE_PUBLISHED;
        }

        return Result.OK;
    }

    /** {@code var.outer.x}, {@code var.copy.time}: the first segment of a built-in is reserved too. */
    private static boolean isBuiltInPrefix(String name)
    {
        for (String builtIn : ModifierMathBuilder.BUILT_INS)
        {
            String rest = builtIn.substring("var.".length());

            if (rest.startsWith(name + "."))
            {
                return true;
            }
        }

        return false;
    }
}
