package mchorse.bbs_mod.rendering.soft;

/**
 * Rules of "No Shading": under Iris a form (or a limb) can opt out of the
 * shader pack lighting by being drawn after the pack has composed the frame,
 * with the BBS model shader. Pure Java; the renderers ask this and never
 * repeat the thresholds.
 */
public final class NoshadingPolicy
{
    private NoshadingPolicy()
    {}

    /**
     * @param alpha        the alpha of the draw (form alpha for a form, the product with the bone alpha for a limb)
     * @param flag         whether the form or the limb asks for no shading
     * @param allowOpaque  the {@code noshading_opaque_forms} setting: when off, no shading only applies below 100 %
     * @param irisWorld    whether this is an Iris world model pass
     * @param shadowPass   whether this is the Iris shadow pass, which is never deferred
     */
    public static boolean needsPostComposite(float alpha, boolean flag, boolean allowOpaque, boolean irisWorld, boolean shadowPass)
    {
        if (!flag || !irisWorld || shadowPass)
        {
            return false;
        }

        return alpha > SoftOpacityPolicy.MIN_VISIBLE && (allowOpaque || alpha < SoftOpacityPolicy.LIVE_DEPTH_WRITE);
    }

    /** A form uses no shading when it asks for it or, in a model, when any of its visible limbs does. */
    public static boolean effectiveFlag(boolean formFlag, boolean anyLimbFlag)
    {
        return formFlag || anyLimbFlag;
    }
}
