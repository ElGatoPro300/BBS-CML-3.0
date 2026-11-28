package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.texture.GlTexture;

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
    public boolean restoreInto(Framebuffer target)
    {
        return this.restoreInto(target, false);
    }

    /** @param opaqueOnly the opaque depth of the pack, without its translucent terrain and forms */
    public boolean restoreInto(Framebuffer target, boolean opaqueOnly)
    {
        IrisDepthBridge.SceneDepth depth = IrisDepthBridge.sceneDepth(opaqueOnly);

        if (depth == null || target == null)
        {
            return false;
        }

        int targetDepth = target.getDepthAttachment() instanceof GlTexture texture ? texture.getGlId() : 0;

        if (targetDepth <= 0 || target.textureWidth != depth.width() || target.textureHeight != depth.height())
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
