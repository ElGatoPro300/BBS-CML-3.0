package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.SoftTransparencyEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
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
    private boolean previewOpen;

    public SoftDrawGate(SoftDrawQueue queue, SoftDrawQueue postComposite)
    {
        this.queue = queue;
        this.postComposite = postComposite;
    }

    /** Whether an editor viewport is drawing inside its soft transparency scope. */
    public boolean isPreviewOpen()
    {
        return this.previewOpen;
    }

    /** Only {@link SoftTransparency#openPreview} opens and closes the scope. */
    void setPreviewOpen(boolean previewOpen)
    {
        this.previewOpen = previewOpen;
    }

    /**
     * @param alpha   the effective alpha of the draw
     * @param preview a form editor, model block or inventory draw, which only defers inside the scope of an editor viewport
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
        if (!SoftTransparencyEvents.DEFER.invoker().mayDefer())
        {
            return false;
        }

        /* Inside a framebuffer form nothing waits for the frame of the pack: the buffer is filled at once, and its own soft queue is flushed into it (see SoftDrawQueue#hold) */
        return !preview && !picking && !FramebufferEmission.inFill() && !this.postComposite.isFlushing() && BBSRendering.isRenderingWorld()
            && BBSRendering.isIrisShadersEnabled() && !BBSRendering.isIrisShadowPass();
    }

    /** The frame-level part of the decision, for callers that check several alphas (the bones of a model). */
    public boolean canDefer(boolean preview, boolean picking)
    {
        if (!SoftTransparencyEvents.DEFER.invoker().mayDefer())
        {
            return false;
        }

        if (picking || this.queue.isFlushing())
        {
            return false;
        }

        /* A preview only queues inside the scope of an editor viewport, which flushes the queue into the viewport when it is done (see SoftTransparency#openPreview); a thumbnail stays live */
        if (preview && !this.previewOpen)
        {
            return false;
        }

        /* Inside a framebuffer form the draws are queued into the queue of its buffer (it is not the frame of the world, but the buffer is flushed when it is filled: see SoftFlushScheduler#flushNested) */
        if (FramebufferEmission.inFill())
        {
            return true;
        }

        if (BBSSettings.irisImprovements != null && !BBSSettings.irisImprovements.get())
        {
            return false;
        }

        /* Everything an editor viewport draws is queued for its own flush, whether or not its entity says it renders in the UI */
        if (this.previewOpen)
        {
            return true;
        }

        /* Casters must reach the shadow map live: the queue never writes shadows. */
        return BBSRendering.isRenderingWorld() && !BBSRendering.isIrisShadowPass();
    }
}
