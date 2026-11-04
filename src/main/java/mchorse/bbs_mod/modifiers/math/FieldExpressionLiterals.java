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
     * The value a drag edits in a text: the last literal, or {@code 0} when the text has none. A literal that ends the text
     * after a binary {@code +} or {@code -} counts with the sign of that operator ({@code bbs.global.x - 3} is {@code -3}), so
     * dragging up always makes the result larger.
     */
    public static double offset(String text)
    {
        Literal literal = last(text);

        if (literal == null)
        {
            return 0D;
        }

        int operator = tailOperator(text, literal);

        return operator >= 0 && text.charAt(operator) == '-' ? -literal.value() : literal.value();
    }

    /**
     * The text with its drag value set to {@code value}, the rest untouched:
     * <ul>
     *   <li>a literal in the middle of the text is replaced in place ({@code 16 + bbs.global.x} becomes {@code 17 + bbs.global.x});</li>
     *   <li>a literal that ends the text after {@code +} or {@code -} is rewritten with its operator ({@code bbs.global.x - 3}
     *       set to 2 is {@code bbs.global.x + 2});</li>
     *   <li>a text with no literal gets one added at its end ({@code bbs.global.x} set to -1 is {@code bbs.global.x - 1}); a value of 0
     *       adds nothing.</li>
     * </ul>
     */
    public static String set(String text, double value)
    {
        if (text == null)
        {
            return "";
        }

        Literal literal = last(text);

        if (literal == null)
        {
            return signed(text.stripTrailing(), value, false);
        }

        int operator = tailOperator(text, literal);

        if (operator >= 0)
        {
            return signed(text.substring(0, operator).stripTrailing(), value, true);
        }

        return text.substring(0, literal.start()) + format(value) + text.substring(literal.end());
    }

    /** The text with its drag value changed by {@code delta}, see {@link #set(String, double)}. */
    public static String add(String text, double delta)
    {
        return set(text, offset(text) + delta);
    }

    /** {@code head + n} or {@code head - n}; with nothing to add (a value of 0 on a text with no literal) the head alone. */
    private static String signed(String head, double value, boolean keepZero)
    {
        String number = format(Math.abs(value));

        if (!keepZero && number.equals("0"))
        {
            return head;
        }

        return head + (value < 0D && !number.equals("0") ? " - " : " + ") + number;
    }

    /** The index of the binary {@code +} or {@code -} right before a literal that ends the text, or -1. */
    private static int tailOperator(String text, Literal literal)
    {
        if (!text.substring(literal.end()).isBlank() || text.charAt(literal.start()) == '-')
        {
            return -1;
        }

        int index = literal.start() - 1;

        while (index >= 0 && text.charAt(index) == ' ')
        {
            index -= 1;
        }

        if (index < 0)
        {
            return -1;
        }

        char c = text.charAt(index);

        return (c == '+' || c == '-') && !isSign(text, index) ? index : -1;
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
