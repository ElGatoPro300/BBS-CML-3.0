package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;

/** The opacity of a copy along the fade of a generator, shared by every planner of copies. Zero-UI. */
public final class CopyOpacity
{
    private CopyOpacity()
    {
    }

    /**
     * @param curve        the curve of the fade, or {@code null} to use {@code interpolation}
     * @param interpolation key of {@code Interpolations.MAP}
     * @param u            position of the copy along the fade (0 newest, 1 oldest)
     * @return the opacity of the copy, between 1 and the minimum
     */
    public static double opacity(IInterp curve, String interpolation, double minOpacity, boolean reverse, double u)
    {
        IInterp interp = curve != null ? curve : Interpolations.MAP.getOrDefault(interpolation, Interpolations.LINEAR);
        double shaped = interp.interpolate(0D, 1D, clamp(u));
        double min = clamp(minOpacity);

        return reverse ? min + (1D - min) * shaped : 1D - (1D - min) * shaped;
    }

    public static double clamp(double value)
    {
        return Math.max(0D, Math.min(1D, value));
    }
}
