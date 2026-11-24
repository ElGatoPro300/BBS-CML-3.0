package mchorse.bbs_mod.modifiers.formula;

import java.util.ArrayList;
import java.util.List;

/**
 * The text of a formula of a Math or Replace modifier: one to three expressions separated by commas that are not inside parentheses
 * (so the commas of a function call such as {@code lerp(a, b, t)} stay where they are). The expressions are the values of the
 * {@code x}, {@code y} and {@code z} axes, as the {@code dx dy dz} of a Shake sample are; with a single expression it is the value of
 * every axis. Pure text, no engine types.
 */
public final class FormulaText
{
    /** The most expressions a formula has: one per axis. */
    public static final int MAX = 3;

    private FormulaText()
    {
    }

    /**
     * The expressions of the text, trimmed, at most {@link #MAX}; one empty expression for an empty text. A text with more than
     * {@link #MAX} top-level commas keeps only the first {@link #MAX} (the validator tells the user about the rest).
     */
    public static List<String> split(String text)
    {
        List<String> parts = new ArrayList<>();
        String source = text == null ? "" : text;
        int depth = 0;
        int start = 0;

        for (int i = 0; i < source.length(); i++)
        {
            char c = source.charAt(i);

            if (c == '(')
            {
                depth += 1;
            }
            else if (c == ')')
            {
                depth = Math.max(0, depth - 1);
            }
            else if (c == ',' && depth == 0)
            {
                parts.add(source.substring(start, i).trim());
                start = i + 1;
            }
        }

        parts.add(source.substring(start).trim());

        return parts.size() > MAX ? new ArrayList<>(parts.subList(0, MAX)) : parts;
    }

    /** Whether the text has more expressions than there are axes. */
    public static boolean hasTooMany(String text)
    {
        int depth = 0;
        int commas = 0;
        String source = text == null ? "" : text;

        for (int i = 0; i < source.length(); i++)
        {
            char c = source.charAt(i);

            depth = c == '(' ? depth + 1 : c == ')' ? Math.max(0, depth - 1) : depth;
            commas += c == ',' && depth == 0 ? 1 : 0;
        }

        return commas >= MAX;
    }

    /**
     * Which expression gives the value of an axis: with one expression, that one for every axis; with two or three, the one of the
     * axis (the missing ones give 0).
     *
     * @param axis 0 for x, 1 for y, 2 for z
     * @return the index into {@link #split}, or {@code -1} when the axis has no expression (it is 0)
     */
    public static int indexFor(List<String> parts, int axis)
    {
        if (parts.size() == 1)
        {
            return 0;
        }

        return axis >= 0 && axis < parts.size() ? axis : -1;
    }
}
