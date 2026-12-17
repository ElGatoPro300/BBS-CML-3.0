package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.mixin.client.iris.IrisRenderingPipelineAccessor;

import net.minecraft.client.renderer.texture.TextureHandle;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.targets.RenderTargets;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL43;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Reads the scene depth the active shader pack rendered, so draws made after
 * the pack composed the frame can still be hidden behind the world. Every
 * Iris class this needs stays in this file.
 */
public final class IrisDepthBridge
{
    private static final Map<GpuTexture, TextureHandle> VULKAN_HANDLES = Collections.synchronizedMap(new WeakHashMap<>());

    private IrisDepthBridge()
    {}

    /**
     * @param texture the depth texture id (real GL id on OpenGL, synthetic RenderPearl registry id on Vulkan)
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

            GpuTexture primary = beforeHands ? targets.getDepthTextureNoHand() : targets.getDepthTexture();
            GpuTexture source = !opaqueOnly && primary != null && !primary.isClosed() ? primary : targets.getDepthTextureNoTranslucents();

            if (source == null || source.isClosed())
            {
                return null;
            }

            int width = targets.getCurrentWidth();
            int height = targets.getCurrentHeight();

            if (width <= 0 || height <= 0)
            {
                return null;
            }

            int texture = resolveId(source);

            return texture > 0 ? new SceneDepth(texture, width, height) : null;
        }
        catch (Throwable ignored)
        {
            /* Iris API drift: callers fall back to drawing without a depth test. */
            return null;
        }
    }

    private static int resolveId(GpuTexture source)
    {
        if (GlState.isOpenGl())
        {
            return source instanceof GlTexture gl ? gl.glId() : 0;
        }

        TextureHandle handle = VULKAN_HANDLES.get(source);

        if (handle == null || handle.textureView() == null || handle.textureView().isClosed())
        {
            GpuDevice device = RenderSystem.tryGetDevice();

            if (device == null)
            {
                return 0;
            }

            GpuTextureView view = device.createTextureView(source);

            handle = new TextureHandle()
            {
                @Override
                public GpuTextureView textureView()
                {
                    return view;
                }

                @Override
                public GpuSampler sampler()
                {
                    return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
                }
            };
            VULKAN_HANDLES.put(source, handle);
        }

        return GpuTextureRegistry.idFor(handle);
    }

    public static void copyDepth(int sourceTexture, int targetTexture, int width, int height)
    {
        if (sourceTexture <= 0 || targetTexture <= 0 || width <= 0 || height <= 0)
        {
            return;
        }

        if (!GlState.isOpenGl())
        {
            GpuDevice device = RenderSystem.tryGetDevice();
            GpuTexture src = GpuTextureRegistry.resolveTexture(sourceTexture);
            GpuTexture dst = GpuTextureRegistry.resolveTexture(targetTexture);

            if (device == null || src == null || src.isClosed() || dst == null || dst.isClosed() || src.getFormat() != dst.getFormat())
            {
                return;
            }

            int w = Math.min(width, Math.min(src.getWidth(0), dst.getWidth(0)));
            int h = Math.min(height, Math.min(src.getHeight(0), dst.getHeight(0)));

            if (w > 0 && h > 0)
            {
                device.createCommandEncoder().copyTextureToTexture(src, dst, 0, 0, 0, 0, 0, w, h);
            }

            return;
        }

        GL43.glCopyImageSubData(sourceTexture, GL11.GL_TEXTURE_2D, 0, 0, 0, 0, targetTexture, GL11.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
    }
}
