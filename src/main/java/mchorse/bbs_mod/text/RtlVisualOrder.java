package mchorse.bbs_mod.text;

import java.text.Bidi;

/** Puts text in the order it is drawn from left to right, for a renderer that cannot reorder it itself. */
public final class RtlVisualOrder
{
    private RtlVisualOrder()
    {}

    /** The text with every right-to-left run reversed and the runs set in their visual order. */
    public static String of(String text)
    {
        Bidi bidi = new Bidi(text, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT);

        if (bidi.isLeftToRight())
        {
            return text;
        }

        int runCount = bidi.getRunCount();

        if (runCount <= 1)
        {
            return reverse(text);
        }

        byte[] levels = new byte[runCount];
        Object[] runs = new Object[runCount];

        for (int run = 0; run < runCount; run++)
        {
            levels[run] = (byte) bidi.getRunLevel(run);
            runs[run] = run;
        }

        Bidi.reorderVisually(levels, 0, runs, 0, runCount);

        StringBuilder visual = new StringBuilder(text.length());

        for (Object entry : runs)
        {
            int run = (Integer) entry;
            String part = text.substring(bidi.getRunStart(run), bidi.getRunLimit(run));

            visual.append((bidi.getRunLevel(run) & 1) == 1 ? reverse(part) : part);
        }

        return visual.toString();
    }

    private static String reverse(String text)
    {
        return new StringBuilder(text).reverse().toString();
    }
}
