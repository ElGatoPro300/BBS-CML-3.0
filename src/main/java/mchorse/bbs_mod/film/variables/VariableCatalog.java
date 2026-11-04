package mchorse.bbs_mod.film.variables;

import java.util.ArrayList;
import java.util.List;

/**
 * The timeline variables a formula context can read. A replay reads its own
 * local tracks and the global tracks of its film; the camera Math clip reads only
 * the global ones; an animation state (later) reads its own local tracks and the
 * globals only inside a film. Zero-UI.
 */
public final class VariableCatalog
{
    private VariableCatalog()
    {
    }

    /**
     * Formula names, locals first: {@code bbs.local.<name>} for the tracks of the
     * host and {@code bbs.global.<name>} for the tracks of the film.
     *
     * @param locals the tracks of the host, or {@code null} when the context has none
     * @param globals the tracks of the film, or {@code null} when there is no film
     */
    public static List<String> formulaNames(VariableTracks locals, VariableTracks globals)
    {
        List<String> names = new ArrayList<>();

        addNames(names, VariableScope.LOCAL, locals);
        addNames(names, VariableScope.GLOBAL, globals);

        return names;
    }

    private static void addNames(List<String> names, VariableScope scope, VariableTracks tracks)
    {
        if (tracks == null)
        {
            return;
        }

        for (String name : tracks.validNames())
        {
            names.add(scope.formulaName(name));
        }
    }
}
