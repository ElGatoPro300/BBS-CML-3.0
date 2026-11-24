package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.modifiers.types.variables.VariableNames;

/**
 * The two namespaces of the variables timeline in formulas: {@code bbs.local.<name>}
 * reads the tracks of the host (a replay, or an animation state) and
 * {@code bbs.global.<name>} the tracks of the film. Zero-UI.
 */
public enum VariableScope
{
    LOCAL("bbs.local."),
    GLOBAL("bbs.global.");

    public final String prefix;

    VariableScope(String prefix)
    {
        this.prefix = prefix;
    }

    /** @return the scope a formula name such as {@code bbs.global.speed} reads, or {@code null} */
    public static VariableScope of(String formulaName)
    {
        for (VariableScope scope : values())
        {
            if (scope.trackName(formulaName) != null)
            {
                return scope;
            }
        }

        return null;
    }

    public String formulaName(String name)
    {
        return this.prefix + name;
    }

    /** @return the track name of a formula name of this scope, or {@code null} when it is not one */
    public String trackName(String formulaName)
    {
        if (formulaName == null || !formulaName.startsWith(this.prefix))
        {
            return null;
        }

        String name = formulaName.substring(this.prefix.length());

        return VariableNames.isIdentifier(name) ? name : null;
    }
}
