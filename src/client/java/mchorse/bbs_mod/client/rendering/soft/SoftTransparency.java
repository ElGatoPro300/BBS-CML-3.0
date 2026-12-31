package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.rendering.soft.SoftBatch;

import java.util.List;
import java.util.function.Supplier;

/**
 * The soft transparency services of the client, built once: renderers ask the
 * gate and submit to a queue, the scheduler flushes the queues on the world events.
 * <ul>
 *     <li>The <b>soft queue</b> holds translucent draws, drawn back to front inside the world render.</li>
 *     <li>The <b>post-composite queue</b> holds the draws that opt out of the shader pack lighting (No shading):
 *     under Iris they are drawn after the pack composed the frame.</li>
 * </ul>
 */
public class SoftTransparency
{
    private final SoftFade fade = new SoftFade();
    private final SoftDrawQueue queue = new SoftDrawQueue(() -> this.submitRetainer);
    private final SoftDrawQueue postComposite = new SoftDrawQueue(() -> this.submitRetainer);
    private final SoftDrawGate gate = new SoftDrawGate(this.queue, this.postComposite);
    private final SoftFlushScheduler scheduler = new SoftFlushScheduler(this.queue, this.postComposite, new SoftEntryRunner(this.fade), new PostCompositeDepth());
    private Supplier<Runnable> submitRetainer;

    public SoftDrawQueue getQueue()
    {
        return this.queue;
    }

    public SoftDrawQueue getPostComposite()
    {
        return this.postComposite;
    }

    /** The opacity of what is being drawn now. */
    public SoftFade getFade()
    {
        return this.fade;
    }

    public SoftDrawGate getGate()
    {
        return this.gate;
    }

    public SoftFlushScheduler getScheduler()
    {
        return this.scheduler;
    }

    /**
     * Retains a resource for every draw submitted to either queue while this scope is open:
     * {@code retainer} is called on each submit and its returned callback runs when that entry
     * finishes or is discarded on the next frame.
     */
    public RetainScope retainSubmissions(Supplier<Runnable> retainer)
    {
        Supplier<Runnable> previous = this.submitRetainer;

        this.submitRetainer = retainer;

        return new RetainScope(this, previous);
    }

    /**
     * Opens the soft scope of an editor viewport: what is queued so far is put aside, the translucent draws of the viewport are queued as in the world,
     * and closing the scope draws them back to front into the viewport and puts the others back. Inside a scope already open, or during a flush, it does nothing.
     */
    public PreviewScope openPreview()
    {
        if (this.gate.isPreviewOpen() || this.queue.isFlushing())
        {
            return new PreviewScope(this, null);
        }

        List<SoftBatch.Entry<SoftDrawEntry>> held = this.queue.hold();

        this.gate.setPreviewOpen(true);

        return new PreviewScope(this, held);
    }

    private void closePreview(List<SoftBatch.Entry<SoftDrawEntry>> held)
    {
        try
        {
            this.scheduler.flushNested();
        }
        finally
        {
            this.gate.setPreviewOpen(false);
            this.queue.restore(held);
        }
    }

    /** The scope opened by {@link #openPreview}; only the one that opened it flushes when it is closed. */
    public static final class PreviewScope implements AutoCloseable
    {
        private final SoftTransparency soft;
        private final List<SoftBatch.Entry<SoftDrawEntry>> held;

        private PreviewScope(SoftTransparency soft, List<SoftBatch.Entry<SoftDrawEntry>> held)
        {
            this.soft = soft;
            this.held = held;
        }

        @Override
        public void close()
        {
            if (this.held != null)
            {
                this.soft.closePreview(this.held);
            }
        }
    }

    /** The scope opened by {@link #retainSubmissions}; restores the outer retainer on close. */
    public static final class RetainScope implements AutoCloseable
    {
        private final SoftTransparency soft;
        private final Supplier<Runnable> previous;

        private RetainScope(SoftTransparency soft, Supplier<Runnable> previous)
        {
            this.soft = soft;
            this.previous = previous;
        }

        @Override
        public void close()
        {
            this.soft.submitRetainer = this.previous;
        }
    }
}
