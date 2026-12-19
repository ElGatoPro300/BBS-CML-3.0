package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTexture;

/**
 * After the shader pack has composed the frame the main framebuffer holds no
 * usable scene depth. This copies the pack's own scene depth back into it, so
 * a draw made now is hidden behind terrain and forms in front of it.
 */
public final class PostCompositeDepth
{
    /**
     * @return {@code true} if the target now holds the scene depth; {@code false} when it could not be
     *         restored (no pack, other size), in which case the draw goes without a depth test
     */
    public boolean restoreInto(RenderTarget target)
    {
        return this.restoreInto(target, false);
    }

    /** @param opaqueOnly the opaque depth of the pack, without its translucent terrain and forms */
    public boolean restoreInto(RenderTarget target, boolean opaqueOnly)
    {
        /* By the time post-composite runs (right before renderItemInHand), Minecraft 26.4 has already cleared
         * mainRenderTarget's depth texture (which Iris aliases as targets.getDepthTexture()). Read Iris's
         * preserved pre-hand / pre-translucent depth snapshots instead. */
        IrisDepthBridge.SceneDepth depth = opaqueOnly ? IrisDepthBridge.sceneDepth(true) : IrisDepthBridge.sceneDepthBeforeHands();

        if (depth == null || target == null)
        {
            return false;
        }

        GpuTexture targetDepth = target.getDepthTexture();

        if (targetDepth == null || targetDepth.isClosed() || target.width != depth.width() || target.height != depth.height())
        {
            return false;
        }

        return IrisDepthBridge.copyDepth(depth.texture(), targetDepth, depth.width(), depth.height());
    }
}
