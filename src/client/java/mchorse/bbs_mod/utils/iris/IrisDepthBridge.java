package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.mixin.client.iris.IrisRenderingPipelineAccessor;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.targets.RenderTargets;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL43;

/**
 * Reads the scene depth the active shader pack rendered, so draws made after
 * the pack composed the frame can still be hidden behind the world. Every
 * Iris class this needs stays in this file.
 */
public final class IrisDepthBridge
{
    private IrisDepthBridge()
    {}

    /**
     * @param texture the depth texture id
     * @param width   its width in pixels
     * @param height  its height in pixels
     */
    public record SceneDepth(int texture, int width, int height)
    {}

    /**
     * The live scene depth of the pack (opaque and translucent terrain, before the hand),
     * or the opaque-only depth when the live one is not available; {@code null} when there
     * is no pack or the Iris internals changed.
     */
    public static SceneDepth sceneDepth()
    {
        return sceneDepth(false, false);
    }

    public static SceneDepth sceneDepthBeforeHands()
    {
        return sceneDepth(false, true);
    }

    /** Selects the opaque-only attachment when requested by a form pass. */
    public static SceneDepth sceneDepth(boolean opaqueOnly)
    {
        return sceneDepth(opaqueOnly, false);
    }

    private static SceneDepth sceneDepth(boolean opaqueOnly, boolean beforeHands)
    {
        try
        {
            WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

            if (!(pipeline instanceof IrisRenderingPipeline irisPipeline))
            {
                return null;
            }

            RenderTargets targets = ((IrisRenderingPipelineAccessor) irisPipeline).bbs$renderTargets();

            if (targets == null)
            {
                return null;
            }

            GpuTexture source = beforeHands ? targets.getDepthTextureNoHand() : targets.getDepthTexture();
            int texture = !opaqueOnly && source instanceof GlTexture gl ? gl.glId() : 0;

            if (texture <= 0)
            {
                texture = targets.getDepthTextureNoTranslucents() instanceof GlTexture gl ? gl.glId() : 0;
            }

            int width = targets.getCurrentWidth();
            int height = targets.getCurrentHeight();

            return texture > 0 && width > 0 && height > 0 ? new SceneDepth(texture, width, height) : null;
        }
        catch (Throwable ignored)
        {
            /* Iris API drift: callers fall back to drawing without a depth test. */
            return null;
        }
    }

    public static void copyDepth(int sourceTexture, int targetTexture, int width, int height)
    {
        if (sourceTexture > 0 && targetTexture > 0 && width > 0 && height > 0)
        {
            GL43.glCopyImageSubData(sourceTexture, GL11.GL_TEXTURE_2D, 0, 0, 0, 0, targetTexture, GL11.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
        }
    }
}
