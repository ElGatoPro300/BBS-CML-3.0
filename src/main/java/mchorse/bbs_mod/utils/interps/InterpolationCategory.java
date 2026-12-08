package mchorse.bbs_mod.utils.interps;

import java.util.Locale;

/**
 * Pure domain classification of {@link IInterp} types into compact UI categories
 * (Basic, Ease In, Ease Out, Ease In/Out, and Curves/Splines).
 */
public enum InterpolationCategory
{
    BASIC,
    EASE_IN,
    EASE_OUT,
    EASE_INOUT,
    CURVES;

    public static InterpolationCategory classify(IInterp interp)
    {
        if (interp == null || interp.getKey() == null)
        {
            return BASIC;
        }

        String key = interp.getKey().toLowerCase(Locale.ROOT);

        if (key.endsWith("_inout"))
        {
            return EASE_INOUT;
        }

        if (key.endsWith("_in"))
        {
            return EASE_IN;
        }

        if (key.endsWith("_out"))
        {
            return EASE_OUT;
        }

        if (key.equals("linear")
            || key.equals("constant")
            || key.equals("step")
            || key.equals("smoothstep")
            || key.equals("smootherstep"))
        {
            return BASIC;
        }

        return CURVES;
    }
}
