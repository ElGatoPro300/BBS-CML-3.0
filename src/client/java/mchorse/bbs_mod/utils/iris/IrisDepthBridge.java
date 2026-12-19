package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.mixin.client.iris.IrisRenderingPipelineAccessor;

import net.minecraft.client.renderer.texture.TextureHandle;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.targets.RenderTargets;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompareOp;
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

    public static boolean copyDepth(int sourceTexture, GpuTexture targetDepth, int width, int height)
    {
        if (sourceTexture <= 0 || targetDepth == null || targetDepth.isClosed() || width <= 0 || height <= 0)
        {
            return false;
        }

        if (GlState.isOpenGl())
        {
            int targetId = targetDepth instanceof GlTexture texture ? texture.glId() : 0;

            if (targetId <= 0)
            {
                return false;
            }

            if (targetId != sourceTexture)
            {
                copyDepth(sourceTexture, targetId, width, height);
            }

            return true;
        }

        GpuDevice device = RenderSystem.tryGetDevice();
        GpuTexture src = GpuTextureRegistry.resolveTexture(sourceTexture);

        if (src == targetDepth)
        {
            return true;
        }

        if (device == null || src == null || src.isClosed())
        {
            return false;
        }

        int w = Math.min(width, Math.min(src.getWidth(0), targetDepth.getWidth(0)));
        int h = Math.min(height, Math.min(src.getHeight(0), targetDepth.getHeight(0)));

        if (w <= 0 || h <= 0)
        {
            return false;
        }

        if ((src.usage() & GpuTexture.USAGE_COPY_SRC) != 0
            && (targetDepth.usage() & GpuTexture.USAGE_COPY_DST) != 0
            && src.getFormat() == targetDepth.getFormat())
        {
            device.createCommandEncoder().copyTextureToTexture(src, targetDepth, 0, 0, 0, 0, 0, w, h);

            return true;
        }

        /* Iris's noHand / noTranslucents depth snapshots are created with USAGE_COPY_DST | USAGE_TEXTURE_BINDING
         * (no USAGE_COPY_SRC), so Vulkan cannot blit them with copyTextureToTexture. Sample and write gl_FragDepth instead. */
        if ((src.usage() & GpuTexture.USAGE_TEXTURE_BINDING) != 0
            && (targetDepth.usage() & GpuTexture.USAGE_RENDER_ATTACHMENT) != 0
            && BBSShaders.depthCopyPipeline != null)
        {
            copyDepthViaPass(sourceTexture, w, h);

            return true;
        }

        return false;
    }

    private static void copyDepthViaPass(int sourceTexture, int width, int height)
    {
        Boolean savedDepthTest = GlState.getDepthTestOverride();
        CompareOp savedDepthFunc = GlState.getDepthFuncOverride();
        Boolean savedPolyOffset = GlState.getPolygonOffsetEnabled();
        Boolean savedBlend = GlState.getBlendEnabledOverride();
        boolean savedCull = GlState.isCullEnabled();
        boolean savedScissor = GlState.isScissorEnabled();
        int[] savedScissorBox = savedScissor ? GlState.getScissorBox() : null;
        boolean savedViewport = GlState.hasViewport();
        int[] savedViewportBox = savedViewport ? GlState.getViewport() : null;

        try (GlState.WriteScope writes = GlState.overrideWrites(true, false))
        {
            BBSRendering.renderOffscreen(() ->
            {
                GlState._viewport(0, 0, width, height);
                GlState._disableScissorTest();
                GlState._enableDepthTest();
                GlState._depthFunc(GL11.GL_ALWAYS);
                GlState.setPolygonOffsetEnabled(false);
                GlState._disableBlend(0);
                GlState._disableCull();
                ShaderDrawScope.setShaderTexture(0, sourceTexture);

                try
                {
                    FullscreenPass.draw(BBSShaders.depthCopyPipeline, null);
                }
                finally
                {
                    ShaderDrawScope.setShaderTexture(0, 0);
                }
            });
        }
        finally
        {
            GlState.setDepthTestOverride(savedDepthTest);
            GlState.setDepthFuncOverride(savedDepthFunc);
            GlState.setPolygonOffsetEnabled(savedPolyOffset);
            GlState.setBlendEnabledOverride(savedBlend);

            if (savedCull)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }

            if (savedScissor && savedScissorBox != null)
            {
                GlState._enableScissorTest();
                GlState._scissorBox(savedScissorBox[0], savedScissorBox[1], savedScissorBox[2], savedScissorBox[3]);
            }
            else
            {
                GlState._disableScissorTest();
            }

            if (savedViewport && savedViewportBox != null)
            {
                GlState._viewport(savedViewportBox[0], savedViewportBox[1], savedViewportBox[2], savedViewportBox[3]);
            }
        }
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
