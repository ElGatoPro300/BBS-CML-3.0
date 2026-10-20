package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;

/**
 * Whether a draw goes to the soft queue or stays live. The policy only knows
 * about alpha; this adds what the frame knows: the shadow pass, previews,
 * picking, a flush in progress, and the user's setting.
 */
public class SoftDrawGate
{
    private final SoftDrawQueue queue;

    public SoftDrawGate(SoftDrawQueue queue)
    {
        this.queue = queue;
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
