package mchorse.bbs_mod.modifiers.math;

import mchorse.bbs_mod.math.IExpression;

/**
 * A compiled formula of the Modifier Math profile. Never throws: an invalid
 * formula keeps its {@link Error} (message and character range, for the red
 * mark in the UI) and evaluates to 0.
 */
public final class ModifierFormula
{
    /**
     * @param start first offending character (inclusive)
     * @param end   end of the offending range (exclusive)
     */
    public record Error(String message, int start, int end)
    {
    }

    private final IExpression expression;
    private final Error error;

    private ModifierFormula(IExpression expression, Error error)
    {
        this.expression = expression;
        this.error = error;
    }

    public static ModifierFormula compile(ModifierMathBuilder builder, String text)
    {
        Error error = ModifierFormulaValidator.validate(builder, text);

        if (error != null)
        {
            return new ModifierFormula(null, error);
        }

        try
        {
            return new ModifierFormula(builder.parse(text), null);
        }
        catch (Exception e)
        {
            String message = e.getMessage() == null ? "Invalid expression" : e.getMessage();

            return new ModifierFormula(null, new Error(message, 0, text.length()));
        }
    }

    public boolean isValid()
    {
        return this.error == null;
    }

    /** @return the error, or {@code null} when valid */
    public Error getError()
    {
        return this.error;
    }

    /** Evaluates with the builder's current variable values; 0 when invalid. */
    public double evaluate()
    {
        return this.expression == null ? 0D : this.expression.doubleValue();
    }

    public boolean evaluateBoolean()
    {
        return this.expression != null && this.expression.booleanValue();
    }
}
