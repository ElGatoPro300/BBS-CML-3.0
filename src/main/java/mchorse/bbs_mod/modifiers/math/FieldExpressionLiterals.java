package mchorse.bbs_mod.modifiers.math;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The numeric literals of a field expression (the text of a modifier parameter such as {@code 16 + bbs.global.strength}).
 * A drag, a wheel step or an arrow key on such a field changes the <em>last</em> literal of the text and keeps the rest.
 *
 * <p>A literal is a run of digits with an optional decimal part ({@code 16}, {@code 0.5}, {@code .25}) that is not part of
 * an identifier (the {@code 2} of {@code bbs.global.x2} is not one). A minus sign belongs to the literal only when it is
 * a sign, not a subtraction: at the start of the text or after an operator, an opening parenthesis or a comma. Zero-UI.</p>
 */
public final class FieldExpressionLiterals
{
    /** Decimals kept when a literal is rewritten, as the trackpads show their numbers. */
    private static final int DECIMALS = 3;

    private FieldExpressionLiterals()
    {
    }

    /** One literal in a text: where it is and its value. */
    public record Literal(int start, int end, double value)
    {
    }

    /** Whether the text is a plain number (no operators, no names): the field is not an expression. */
    public static boolean isPlainNumber(String text)
    {
        if (text == null)
        {
            return false;
        }

        try
        {
            Double.parseDouble(text.trim());

            return !text.trim().isEmpty();
        }
        catch (NumberFormatException e)
        {
            return false;
        }
    }

    /** Whether the text names something (a letter or an underscore): a variable, a function. Plain arithmetic does not. */
    public static boolean hasName(String text)
    {
        if (text == null)
        {
            return false;
        }

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (Character.isLetter(c) || c == '_')
            {
                return true;
            }
        }

        return false;
    }

    /** @return the last numeric literal of the text, or {@code null} when it has none */
    public static Literal last(String text)
    {
        if (text == null)
        {
            return null;
        }

        int i = text.length() - 1;

        while (i >= 0)
        {
            if (!isDigit(text, i))
            {
                i -= 1;

                continue;
            }

            /* The run of digits and dots this digit ends */
            int end = i + 1;
            int start = i;

            while (start > 0 && (isDigit(text, start - 1) || text.charAt(start - 1) == '.'))
            {
                start -= 1;
            }

            /* A number inside an identifier (x2, bbs.global.a1) is not a literal */
            if (start > 0 && isIdentifierPart(text.charAt(start - 1)) && !isDigit(text, start - 1) && text.charAt(start - 1) != '.')
            {
                i = start - 1;

                continue;
            }

            /* A run that came after a name through dots (bbs.x.1) is no literal either */
            if (start > 0 && text.charAt(start - 1) == '.')
            {
                i = start - 1;

                continue;
            }

            String run = text.substring(start, end);

            try
            {
                double value = Double.parseDouble(run);

                /* A sign belongs to the literal when it is a sign */
                int from = start;
                int sign = start - 1;

                while (sign >= 0 && text.charAt(sign) == ' ')
                {
                    sign -= 1;
                }

                if (sign >= 0 && text.charAt(sign) == '-' && isSign(text, sign))
                {
                    from = sign;
                    value = -value;
                }

                return new Literal(from, end, value);
            }
            catch (NumberFormatException e)
            {
                i = start - 1;
            }
        }

        return null;
    }

    /**
     * The text with its last literal changed by {@code delta}, the rest untouched.
     *
     * @return the same text when it has no literal
     */
    public static String add(String text, double delta)
    {
        Literal literal = last(text);

        if (literal == null)
        {
            return text;
        }

        return text.substring(0, literal.start()) + format(literal.value() + delta) + text.substring(literal.end());
    }

    /** A number as a literal: up to three decimals, no trailing zeros ({@code 17}, {@code 0.75}, {@code -2}). */
    public static String format(double value)
    {
        BigDecimal number = BigDecimal.valueOf(value).setScale(DECIMALS, RoundingMode.HALF_EVEN).stripTrailingZeros();

        if (number.signum() == 0)
        {
            return "0";
        }

        return number.toPlainString();
    }

    private static boolean isDigit(String text, int index)
    {
        char c = text.charAt(index);

        return c >= '0' && c <= '9';
    }

    private static boolean isIdentifierPart(char c)
    {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    /** Whether the minus at an index is a sign: nothing before it, or an operator, an opening parenthesis or a comma. */
    private static boolean isSign(String text, int minus)
    {
        int before = minus - 1;

        while (before >= 0 && text.charAt(before) == ' ')
        {
            before -= 1;
        }

        if (before < 0)
        {
            return true;
        }

        char c = text.charAt(before);

        return c == '+' || c == '-' || c == '*' || c == '/' || c == '^' || c == '%' || c == '(' || c == ',';
    }
}
