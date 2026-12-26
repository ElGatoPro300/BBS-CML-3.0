package mchorse.bbs_mod.api.client.render;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.utils.pose.Transform;

/** What an addon needs to know of a model block before BBS draws it: lights and shadows are placed first. */
public final class ModelBlockApi
{
    private ModelBlockApi()
    {}

    /**
     * The transform the block is drawn with. One that looks at the camera is turned for this frame, and so is the head of its
     * entity, as when it is drawn: ask once for each block and frame and keep the answer. Client thread only.
     *
     * @return the one of the block itself when it does not look at the camera, so it must not be changed
     */
    public static Transform getDrawnTransform(ModelBlockEntity block, float tickDelta)
    {
        return ModelBlockEntityRenderer.getDrawnTransform(block, tickDelta);
    }
}
