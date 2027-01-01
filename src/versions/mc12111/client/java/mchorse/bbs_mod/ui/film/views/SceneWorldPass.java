package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawEntry;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.rendering.soft.SoftBatch;

import java.util.List;

/** Keeps a secondary world's deferred draws and shader eligibility inside that view. */
final class SceneWorldPass implements AutoCloseable
{
    private final boolean world = BBSRendering.renderingWorld;
    private final SoftTransparency soft = BBSModClient.getSoftTransparency();
    private final List<SoftBatch.Entry<SoftDrawEntry>> held = this.soft.getQueue().hold();
    private final List<SoftBatch.Entry<SoftDrawEntry>> post = this.soft.getPostComposite().hold();

    SceneWorldPass()
    {
        BBSRendering.renderingWorld = true;
    }

    void finish()
    {
        this.soft.getScheduler().onWorldRenderEnd();
    }

    @Override
    public void close()
    {
        try
        {
            /* Failed views must not replay their unfinished draws in the primary camera. */
            this.soft.getQueue().beginFrame();
            this.soft.getPostComposite().beginFrame();
            this.soft.getQueue().restore(this.held);
            this.soft.getPostComposite().restore(this.post);
        }
        finally
        {
            BBSRendering.renderingWorld = this.world;
        }
    }
}
