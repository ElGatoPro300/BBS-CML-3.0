package mchorse.bbs_mod.rendering.armor;

import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;

/**
 * Rules of armor, trims and glint on a soft (transparent) form. Pure Java: the
 * armor renderer asks this and never repeats the thresholds. An opaque form
 * keeps the live path and none of this applies.
 */
public final class SoftArmorPolicy
{
    /** Below this effective opacity the glint is not drawn at all. */
    public static final float GLINT_MIN_VISIBLE = 0.05F;

    private SoftArmorPolicy()
    {}

    /** The faces of a surface that a soft draw keeps. */
    public enum Faces
    {
        FRONT, BACK, BOTH
    }

    /**
     * The surfaces of one armor cube, in the order they are drawn at the same
     * sort position: far to near, so the trim seen from inside goes first.
     */
    public enum Layer
    {
        TRIM_INNER(Faces.BACK, ArmorTrimShells.INNER_SCALE),
        BASE(Faces.BOTH, 1F),
        TRIM_OUTER(Faces.FRONT, ArmorTrimShells.OUTER_SCALE),
        GLINT(Faces.BOTH, 1F);

        private final Faces faces;
        private final float scale;

        Layer(Faces faces, float scale)
        {
            this.faces = faces;
            this.scale = scale;
        }

        public Faces faces()
        {
            return this.faces;
        }

        public float scale()
        {
            return this.scale;
        }

        /** The tie-break of the sort key: later layers are drawn after earlier ones of the same cube. */
        public int tieBreak()
        {
            return this.ordinal();
        }
    }

    /** Whether the armor of a form with this opacity is drawn through the soft queue. */
    public static boolean isSoft(float alpha)
    {
        return SoftOpacityPolicy.classify(alpha) == SoftClass.SOFT;
    }

    /** Whether the armor is drawn at all. */
    public static boolean isVisible(float alpha)
    {
        return SoftOpacityPolicy.classify(alpha) != SoftClass.HIDDEN;
    }

    /** Nearly opaque forms keep depth for their armor, as the form limbs do; below that no armor layer writes depth. */
    public static boolean writesDepth(float alpha)
    {
        return SoftOpacityPolicy.isNearlyOpaque(alpha);
    }

    public static boolean glintVisible(float alpha)
    {
        return alpha >= GLINT_MIN_VISIBLE;
    }

    /**
     * Scale of the glint color. The glint blend adds source times source, so the
     * square root of the opacity makes the added light follow the opacity.
     */
    public static float glintFactor(float alpha)
    {
        if (!glintVisible(alpha))
        {
            return 0F;
        }

        return (float) Math.sqrt(Math.min(1F, alpha));
    }
}
