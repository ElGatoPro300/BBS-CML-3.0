package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.rendering.soft.NoshadingPolicy;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;

/**
 * Whether a draw goes to the soft queue or stays live. The policy only knows
 * about alpha; this adds what the frame knows: the shadow pass, previews,
 * picking, a flush in progress, and the user's setting.
 */
public class SoftDrawGate
{
    private final SoftDrawQueue queue;
    private final SoftDrawQueue postComposite;

    public SoftDrawGate(SoftDrawQueue queue, SoftDrawQueue postComposite)
    {
        this.queue = queue;
        this.postComposite = postComposite;
    }

    /**
     * @param alpha   the effective alpha of the draw
     * @param preview a form editor, model block or inventory draw, which never defers
     * @param picking a picking pass, which never defers
     * @return {@code true} if the draw must be queued instead of drawn now
     */
    public boolean shouldDefer(float alpha, boolean preview, boolean picking)
    {
        return SoftOpacityPolicy.isSoft(alpha) && this.canDefer(preview, picking);
    }

    /**
     * Whether a draw that asks for no shading must go to the post-composite queue instead of the Iris pass.
     * The alpha rules are {@link NoshadingPolicy}'s; this adds the frame context.
     *
     * @param flag whether the form (or one of its limbs) asks for no shading
     */
    public boolean shouldDeferPostComposite(float alpha, boolean flag, boolean preview, boolean picking)
    {
        if (!this.canDeferPostComposite(preview, picking))
        {
            return false;
        }

        boolean allowOpaque = BBSSettings.noshadingOpaqueForms == null || BBSSettings.noshadingOpaqueForms.get();

        return NoshadingPolicy.needsPostComposite(alpha, flag, allowOpaque, BBSRendering.isIrisShadersEnabled(), BBSRendering.isIrisShadowPass());
    }

    /**
     * The frame-level part of the no shading decision: an Iris world draw that is not a preview, a picking
     * pass, the shadow pass or a flush. Without a shader pack there is nothing to opt out of.
     */
    public boolean canDeferPostComposite(boolean preview, boolean picking)
    {
        return !preview && !picking && !this.postComposite.isFlushing() && BBSRendering.isRenderingWorld()
            && BBSRendering.isIrisShadersEnabled() && !BBSRendering.isIrisShadowPass();
    }

    /** The frame-level part of the decision, for callers that check several alphas (the bones of a model). */
    public boolean canDefer(boolean preview, boolean picking)
    {
        if (preview || picking || this.queue.isFlushing())
        {
            return false;
        }

        if (BBSSettings.irisImprovements != null && !BBSSettings.irisImprovements.get())
        {
            return false;
        }

        /* Casters must reach the shadow map live: the queue never writes shadows. */
        return BBSRendering.isRenderingWorld() && !BBSRendering.isIrisShadowPass();
    }
}
