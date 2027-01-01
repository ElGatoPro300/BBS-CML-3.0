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
    public static final float GLINT_MIN_VISIBLE = 0.005F;

    private SoftArmorPolicy()
    {}

    /**
     * Whether the winding of the model quads, under the matrices the armor is drawn with, makes the faces that
     * look away from the viewer the ones a culled layer keeps. False: a culled layer keeps the faces that look at
     * the viewer, as for any model. (It was set to true on a wrong reading of a screenshot: with it the "near" layers
     * drew the far faces and the other way round, which hid the trims as soon as the armor wrote depth and drew the
     * opposite faces of the armor over the limbs.)
     */
    public static final boolean MODEL_WINDING_FLIPPED = false;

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
     * The center of one piece of a soft limb of the form, in eye space.
     *
     * @param bone the bone the piece belongs to
     * @param own  whether that is the bone the armor dresses
     */
    public record LimbPoint(String bone, double x, double y, double z, boolean own)
    {
        public double distanceSq()
        {
            return x * x + y * y + z * z;
        }
    }

    /**
     * The squared distance a layer of an armor cube sorts at. The cube sorts by its own geometry, the distance of its
     * center. Where the center of another limb piece lies inside the depth span of the cube the order is a guess
     * (adjacent boxes of different sizes, like a chest under a head), and there the armor takes the order the limb it
     * dresses has with that piece, which the limb sorting gets right. Outside that span, and for an armor that does
     * not enclose any piece of its limb (a pauldron over the shoulder), the geometry of the armor decides. At the
     * end the far faces are kept behind the farthest piece of its own limb inside the cube and the near faces in
     * front of the nearest.
     *
     * @param halfFull      half of the extent of the cube along the view ray
     * @param enclosedMinSq the smallest squared distance of the pieces of its own limb inside the cube, NaN when none
     * @param enclosedMaxSq the largest
     * @param othersSq      the squared distances of the pieces of the other bones
     */
    public static double layerKeySq(Layer layer, double centerDistance, double halfSize, double halfFull, double enclosedMinSq, double enclosedMaxSq, double[] othersSq)
    {
        double distance = sortDistance(layer, centerDistance, halfSize);
        double own = distance * distance;

        if (Double.isNaN(enclosedMinSq) || Double.isNaN(enclosedMaxSq))
        {
            return own;
        }

        double limb = layer.isFar() ? enclosedMaxSq : enclosedMinSq;
        double spanLo = Math.max(0D, centerDistance - halfFull);
        double spanHi = centerDistance + halfFull;
        double lo = Double.NEGATIVE_INFINITY;
        double hi = Double.POSITIVE_INFINITY;

        spanLo *= spanLo;
        spanHi *= spanHi;

        for (double other : othersSq)
        {
            if (other <= spanLo || other >= spanHi)
            {
                continue;
            }

            if (limb > other)
            {
                lo = Math.max(lo, Math.nextUp(other));
            }
            else if (limb < other)
            {
                hi = Math.min(hi, Math.nextDown(other));
            }
        }

        double key = lo > hi ? limb : Math.min(Math.max(own, lo), hi);

        return layer.isFar() ? Math.max(key, enclosedMaxSq) : Math.min(key, enclosedMinSq);
    }

    /** The tie-break of a layer: behind (negative) or in front of (positive) the limb draws at the same distance when it encloses some. */
    public static int layerTieBreak(Layer layer, boolean enclosing)
    {
        if (!enclosing)
        {
            return layer.tieBreak();
        }

        return layer.isFar() ? layer.tieBreak() - 10 : layer.tieBreak() + 10;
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

    /**
     * The opacity the armor of a limb is drawn with. The armor follows the opacity only when the form or the limb it
     * is worn on asks for it (the toggles "apply opacity to armor"); then it is the opacity of the form times the
     * color alpha of the limb. Otherwise it stays opaque, whatever the opacity of the form.
     */
    public static float armorAlpha(boolean formApplies, boolean limbApplies, float formAlpha, float limbAlpha)
    {
        if (!formApplies && !limbApplies)
        {
            return 1F;
        }

        return SoftOpacityPolicy.effectiveAlpha(formAlpha, limbAlpha);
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
