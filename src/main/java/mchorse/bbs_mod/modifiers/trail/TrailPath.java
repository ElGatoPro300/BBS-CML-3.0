package mchorse.bbs_mod.modifiers.trail;

/**
 * Length of the path a form travels, step by step. A step longer than the
 * break distance is a cut (teleport, film cut), not travel, and adds nothing.
 * Zero-UI.
 */
public final class TrailPath
{
    private TrailPath()
    {
    }

    /**
     * @param breakDistance steps longer than this count as zero; at most 0 disables the check
     */
    public static double increment(double dx, double dy, double dz, double breakDistance)
    {
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);

        return breakDistance > 0D && length > breakDistance ? 0D : length;
    }
}
