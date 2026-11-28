package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.backend.opengl.GlTexture;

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
        IrisDepthBridge.SceneDepth depth = IrisDepthBridge.sceneDepth(opaqueOnly);

        if (depth == null || target == null)
        {
            return false;
        }

        int targetDepth = target.getDepthTexture() instanceof GlTexture texture ? texture.glId() : 0;

        if (targetDepth <= 0 || target.width != depth.width() || target.height != depth.height())
        {
            return false;
        }

        if (targetDepth != depth.texture())
        {
            IrisDepthBridge.copyDepth(depth.texture(), targetDepth, depth.width(), depth.height());
        }

        return true;
    }
}
