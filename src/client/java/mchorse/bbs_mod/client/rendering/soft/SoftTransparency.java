package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.rendering.soft.SoftBatch;

import java.util.List;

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
    private final SoftDrawQueue queue = new SoftDrawQueue();
    private final SoftDrawQueue postComposite = new SoftDrawQueue();
    private final SoftDrawGate gate = new SoftDrawGate(this.queue, this.postComposite);
    private final SoftFlushScheduler scheduler = new SoftFlushScheduler(this.queue, this.postComposite, new SoftEntryRunner(), new PostCompositeDepth());

    public SoftDrawQueue getQueue()
    {
        return this.queue;
    }

    public SoftDrawQueue getPostComposite()
    {
        return this.postComposite;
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
}
