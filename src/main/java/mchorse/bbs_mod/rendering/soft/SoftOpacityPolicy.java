package mchorse.bbs_mod.rendering.soft;

/**
 * Domain policy of soft (translucent) opacity: which alpha is hidden, soft or
 * opaque, and the rules that follow from it. Pure Java, no engine types, so
 * every renderer shares one set of thresholds.
 */
public final class SoftOpacityPolicy
{
    /** At or below this alpha nothing is visible: no draw, no depth. */
    public static final float MIN_VISIBLE = 0.001F;
    /**
     * From this alpha up a soft draw is nearly opaque: what is behind its own front surface cannot be seen anyway,
     * so it keeps the depth write (the nearest surface wins, in any draw order) instead of being sorted surface by surface.
     */
    public static final float NEARLY_OPAQUE = 0.9F;
    /** From this alpha up a draw is treated as opaque and keeps the live path. */
    public static final float LIVE_DEPTH_WRITE = 0.999F;
    /** A texel with less alpha than this is a hole of its texture: it is left out whatever the opacity of the form is. */
    public static final float TEXTURE_CUT = 0.1F;

    private SoftOpacityPolicy()
    {}

    public static SoftClass classify(float alpha)
    {
        if (alpha <= MIN_VISIBLE)
        {
            return SoftClass.HIDDEN;
        }

        return alpha >= LIVE_DEPTH_WRITE ? SoftClass.OPAQUE : SoftClass.SOFT;
    }

    /**
     * What a program that tests the alpha of the texture times the opacity has to leave out, so the holes of the texture stay the same ones
     * at any opacity and the form is seen until it has none.
     */
    public static float cutOf(float alpha)
    {
        return TEXTURE_CUT * Math.max(0F, Math.min(1F, alpha));
    }

    public static boolean isNearlyOpaque(float alpha)
    {
        return alpha >= NEARLY_OPAQUE;
    }

    public static boolean isSoft(float alpha)
    {
        return classify(alpha) == SoftClass.SOFT;
    }

    /**
     * The alpha the soft gate decides with: the form alpha times the lowest
     * alpha of the bones that are visible at all. The vertices still multiply
     * form and bone alpha once; this value is only for the gate.
     */
    public static float effectiveAlpha(float formAlpha, float minBoneAlpha)
    {
        return formAlpha * minBoneAlpha;
    }

    /**
     * The lowest alpha among the given bone alphas, ignoring bones that are
     * fully transparent (an anchor bone at alpha 0 must not force a soft path).
     * Returns 1 when no bone counts.
     */
    public static float minVisibleBoneAlpha(float... boneAlphas)
    {
        float min = 1F;

        for (float alpha : boneAlphas)
        {
            if (alpha > MIN_VISIBLE && alpha < min)
            {
                min = alpha;
            }
        }

        return min;
    }

    /**
     * The class of one bone of a model: form alpha times bone alpha, the same
     * value the vertices end up with.
     */
    public static SoftClass classifyBone(float formAlpha, float boneAlpha)
    {
        return classify(effectiveAlpha(formAlpha, boneAlpha));
    }

    /**
     * With several soft bones the colour pass of each one leaves depth alone (so
     * a far soft bone is not erased by a near one) and a separate depth-only
     * stamp follows; a single soft bone writes depth with its colour.
     */
    public static boolean boneColorWritesDepth(int softBoneCount)
    {
        return softBoneCount < 2;
    }

    public static boolean needsDepthStamp(int softBoneCount)
    {
        return softBoneCount >= 2;
    }

    /**
     * The squared distance the depth stamp of a form sorts at: a little nearer than the nearest soft limb piece, so
     * that what is drawn nearer than every piece but is part of the form (the near faces of its armor, which may lie
     * inside a limb) is drawn before the stamp and is not tested against the depth of the limbs.
     */
    public static double stampDistanceSq(double nearestSq, double lead)
    {
        double distance = Math.max(0D, Math.sqrt(nearestSq) - lead);

        return distance * distance;
    }

    /** A deferred draw writes depth whenever it is visible, so it does not see through itself. */
    public static boolean writesDepth(float alpha)
    {
        return alpha > MIN_VISIBLE;
    }
}
