package mchorse.bbs_mod.modifiers.types.variables;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluation cache of one {@link VariablesModifier}: the formula runtime of its rules (see {@link ModifierFormulaRuntime}) and the
 * parsed patterns of its rules. Not thread-safe; one per modifier instance, used by the host that evaluates it.
 */
final class RuleRuntime extends ModifierFormulaRuntime
{
    private final Map<String, double[]> patterns = new HashMap<>();

    /** Numbers of a comma separated pattern; entries that are not numbers count as 0. */
    double[] pattern(String text)
    {
        return this.patterns.computeIfAbsent(text == null ? "" : text, (t) ->
        {
            String[] parts = t.split(",");
            List<Double> values = new ArrayList<>();

            for (String part : parts)
            {
                String trimmed = part.trim();

                if (trimmed.isEmpty())
                {
                    continue;
                }

                try
                {
                    values.add(Double.parseDouble(trimmed));
                }
                catch (NumberFormatException e)
                {
                    values.add(0D);
                }
            }

            double[] out = new double[values.size()];

            for (int i = 0; i < out.length; i++)
            {
                out[i] = values.get(i);
            }

            return out;
        });
    }

    /** Whether every entry of the pattern is a number (for the red mark in the UI). */
    static boolean isValidPattern(String text)
    {
        if (text == null || text.trim().isEmpty())
        {
            return false;
        }

        for (String part : text.split(","))
        {
            try
            {
                Double.parseDouble(part.trim());
            }
            catch (NumberFormatException e)
            {
                return false;
            }
        }

        return true;
    }
}
