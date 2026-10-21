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

    /**
     * Whether the winding of the model quads, under the matrices the armor is drawn with, makes the faces that
     * look away from the viewer the ones a culled layer keeps. Found in game: true.
     */
    public static final boolean MODEL_WINDING_FLIPPED = true;

    /** The faces of a surface that a soft draw keeps: the ones toward the viewer, or the ones away from it. */
    public enum Faces
    {
        FRONT, BACK
    }

    /**
     * The surfaces of one armor cube in draw order, far to near, around the limb the armor encloses: the far
     * faces of the armor and of the trim first, then (in the queue) the limb, then the near faces. Splitting the
     * armor by face side is what keeps the limb from being drawn over the near faces or under the far ones.
     */
    public enum Layer
    {
        BASE_BACK(Faces.BACK, 1F),
        TRIM_INNER(Faces.BACK, ArmorTrimShells.INNER_SCALE),
        BASE_FRONT(Faces.FRONT, 1F),
        TRIM_OUTER(Faces.FRONT, ArmorTrimShells.OUTER_SCALE),
        GLINT(Faces.FRONT, 1F);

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

        public boolean isTrim()
        {
            return this == TRIM_INNER || this == TRIM_OUTER;
        }

        public boolean isBase()
        {
            return this == BASE_BACK || this == BASE_FRONT;
        }

        /** Whether the layer sorts behind the limb inside the cube (its far faces). */
        public boolean isFar()
        {
            return this.faces == Faces.BACK;
        }

        /** Whether the quads are written backwards, so that a culled layer keeps the faces this layer wants. */
        public boolean reversesWinding()
        {
            return (this.faces == Faces.BACK) != MODEL_WINDING_FLIPPED;
        }

        /** The tie-break of the sort key: later layers are drawn after earlier ones of the same cube. */
        public int tieBreak()
        {
            return this.ordinal();
        }
    }

    /**
     * The distance a layer of a cube sorts at, given the distance of its center and the half size of the cube:
     * the far faces sit behind the center and the near faces in front of it, so a limb with the same center is
     * drawn between them.
     */
    public static double sortDistance(Layer layer, double centerDistance, double halfSize)
    {
        double distance = centerDistance + (layer.isFar() ? halfSize : -halfSize);

        return Math.max(0D, distance);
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
