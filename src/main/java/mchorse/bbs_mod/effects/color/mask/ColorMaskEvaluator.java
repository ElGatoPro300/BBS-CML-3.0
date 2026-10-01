package mchorse.bbs_mod.effects.color.mask;

/** Engine-independent reference for geometry adapters and shader parity checks. */
public final class ColorMaskEvaluator
{
    /** Disabled means unrestricted (1); a degenerate enabled volume affects nothing (0). */
    public static float weight(SpatialColorMask mask, double x, double y, double z)
    {
        if (!mask.enabled())
        {
            return 1F;
        }

        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
            || mask.size().x() == 0F || mask.size().y() == 0F || mask.size().z() == 0F)
        {
            return 0F;
        }

        x -= mask.position().x();
        y -= mask.position().y();
        z -= mask.position().z();

        /* Inverse of T * Rz * Ry * Rx * S: undo Z, Y, X, then scale. */
        double angle = Math.toRadians(mask.rotation().z());
        double cosine = Math.cos(angle);
        double sine = Math.sin(angle);
        double previous = x;

        x = cosine * x + sine * y;
        y = -sine * previous + cosine * y;
        angle = Math.toRadians(mask.rotation().y());
        cosine = Math.cos(angle);
        sine = Math.sin(angle);
        previous = x;
        x = cosine * x - sine * z;
        z = sine * previous + cosine * z;
        angle = Math.toRadians(mask.rotation().x());
        cosine = Math.cos(angle);
        sine = Math.sin(angle);
        previous = y;
        y = cosine * y + sine * z;
        z = -sine * previous + cosine * z;

        x = 2D * x / mask.size().x();
        y = 2D * y / mask.size().y();
        z = 2D * z / mask.size().z();

        double radius = mask.shape() == SpatialColorMask.Shape.BOX
            ? Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)))
            : Math.sqrt(x * x + y * y + z * z);

        if (mask.softness() == 0F)
        {
            return radius <= 1D ? 1F : 0F;
        }

        /* Softness is an inward fraction of the normalized radius, not world distance. */
        double t = Math.max(0D, Math.min(1D, (1D - radius) / mask.softness()));

        return (float) (t * t * (3D - 2D * t));
    }

    private ColorMaskEvaluator()
    {}
}
