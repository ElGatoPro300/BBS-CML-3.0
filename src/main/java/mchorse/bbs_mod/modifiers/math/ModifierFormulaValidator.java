package mchorse.bbs_mod.modifiers.math;

import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Position-aware checks run before the engine parses a formula, so the UI can
 * mark the offending range: illegal characters, unbalanced parentheses,
 * unknown functions / variables and unknown interpolation names.
 */
final class ModifierFormulaValidator
{
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_.]*");
    private static final Pattern EASE_NAME = Pattern.compile("ease\\s*\\(\\s*\"([^\"]*)\"");
    private static final String ALLOWED = "+-/*%^&|<>=!?:.,()\"'@~[]_ \t";

    private ModifierFormulaValidator()
    {
    }

    /** @return the first problem, or {@code null} */
    static ModifierFormula.Error validate(ModifierMathBuilder builder, String text)
    {
        if (text == null || text.trim().isEmpty())
        {
            return new ModifierFormula.Error("Empty expression", 0, 0);
        }

        char[] masked = text.toCharArray();
        boolean inString = false;

        for (int i = 0; i < masked.length; i++)
        {
            char c = masked[i];

            if (c == '"')
            {
                inString = !inString;

                continue;
            }

            if (inString)
            {
                masked[i] = ' ';

                continue;
            }

            boolean plain = c < 128 && Character.isLetterOrDigit(c);

            if (!plain && ALLOWED.indexOf(c) < 0)
            {
                return new ModifierFormula.Error("Illegal character '" + c + "'", i, i + 1);
            }
        }

        ModifierFormula.Error parentheses = checkParentheses(masked);

        if (parentheses != null)
        {
            return parentheses;
        }

        ModifierFormula.Error names = checkNames(builder, new String(masked));

        return names != null ? names : checkEase(text);
    }

    private static ModifierFormula.Error checkParentheses(char[] masked)
    {
        Deque<Integer> open = new ArrayDeque<>();

        for (int i = 0; i < masked.length; i++)
        {
            if (masked[i] == '(')
            {
                open.push(i);
            }
            else if (masked[i] == ')')
            {
                if (open.isEmpty())
                {
                    return new ModifierFormula.Error("Unmatched ')'", i, i + 1);
                }

                open.pop();
            }
        }

        if (!open.isEmpty())
        {
            int at = open.peek();

            return new ModifierFormula.Error("Unclosed '('", at, at + 1);
        }

        return null;
    }

    private static ModifierFormula.Error checkNames(ModifierMathBuilder builder, String masked)
    {
        Matcher matcher = IDENTIFIER.matcher(masked);

        while (matcher.find())
        {
            int start = matcher.start();

            /* Digits followed by letters (1e5) are not identifiers. */
            if (start > 0 && Character.isDigit(masked.charAt(start - 1)))
            {
                continue;
            }

            String name = matcher.group();
            int next = matcher.end();

            while (next < masked.length() && masked.charAt(next) == ' ')
            {
                next++;
            }

            boolean call = next < masked.length() && masked.charAt(next) == '(';

            if (call && !builder.functions.containsKey(name))
            {
                return new ModifierFormula.Error("Unknown function '" + name + "'", start, matcher.end());
            }

            if (!call && !builder.variables.containsKey(name))
            {
                return new ModifierFormula.Error("Unknown variable '" + name + "'", start, matcher.end());
            }
        }

        return null;
    }

    private static ModifierFormula.Error checkEase(String text)
    {
        Matcher matcher = EASE_NAME.matcher(text);

        while (matcher.find())
        {
            if (!Interpolations.MAP.containsKey(matcher.group(1)))
            {
                return new ModifierFormula.Error(
                    "Unknown interpolation '" + matcher.group(1) + "'", matcher.start(1), matcher.end(1)
                );
            }
        }

        return null;
    }
}
