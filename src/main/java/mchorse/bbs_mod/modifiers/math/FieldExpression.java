package mchorse.bbs_mod.modifiers.math;

import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.Variable;

import java.util.Map;

/**
 * The expression of a modifier parameter (such as {@code 16 + bbs.global.strength}), parsed once with the Modifier Math profile and
 * evaluated at a tick with the variables of the timeline read from a {@link FilmVariablesLookup}. A text that does not parse
 * is not an error: it is an invalid expression and reads {@code 0}, and the variables it names that the lookup cannot read read
 * {@code 0} too (the lookup notes them). One instance per text, kept by whoever evaluates it; not thread-safe. Zero-UI.
 */
public final class FieldExpression
{
    private final String text;
    private final ModifierMathBuilder builder = new ModifierMathBuilder();
    private IExpression value;

    public FieldExpression(String text)
    {
        this.text = text == null ? "" : text;

        try
        {
            this.value = this.builder.parse(this.text);
        }
        catch (Exception e)
        {
            this.value = null;
        }
    }

    public String getText()
    {
        return this.text;
    }

    /** Whether the text parsed: an invalid expression always evaluates to 0. */
    public boolean isValid()
    {
        return this.value != null;
    }

    /**
     * @param lookup the timeline variables at the tick of the evaluation
     * @param tick   the tick ({@code var.tick} in the formula)
     * @return the value, or {@code 0} for an invalid expression or a result that is not a finite number
     */
    public double evaluate(FilmVariablesLookup lookup, double tick)
    {
        if (this.value == null)
        {
            return 0D;
        }

        this.builder.setTick(tick);

        for (Map.Entry<String, Variable> entry : this.builder.getTimelineVariables().entrySet())
        {
            entry.getValue().set(lookup.value(entry.getKey()));
        }

        try
        {
            double result = this.value.get().doubleValue();

            return Double.isFinite(result) ? result : 0D;
        }
        catch (Exception e)
        {
            return 0D;
        }
    }
}
