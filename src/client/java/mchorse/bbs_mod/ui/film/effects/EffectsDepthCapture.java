package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Owns a stable world-depth snapshot, independent of the last framebuffer a render pass left bound. */
final class EffectsDepthCapture
{
    private Framebuffer source;
    private Texture texture;

    Texture texture()
    {
        return this.texture;
    }

    boolean capture()
    {
        if (!GlState.isOpenGl())
        {
            RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            GpuTexture depthGpu = main != null ? main.getDepthTexture() : null;
            int width = main != null ? main.width : 0;
            int height = main != null ? main.height : 0;
            IrisDepthBridge.SceneDepth iris = BBSRendering.isIrisShadersEnabled() ? IrisDepthBridge.sceneDepth() : null;

            if (iris != null)
            {
                GpuTexture irisGpu = GpuTextureRegistry.resolveTexture(iris.texture());

                if (irisGpu != null && !irisGpu.isClosed())
                {
                    depthGpu = irisGpu;
                    width = iris.width();
                    height = iris.height();
                }
            }

            if (depthGpu == null || depthGpu.isClosed() || width <= 0 || height <= 0)
            {
                return false;
            }

            if (this.texture == null || this.texture.width != width || this.texture.height != height)
            {
                if (this.texture != null)
                {
                    this.texture.delete();
                }

                this.texture = OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, GL11.GL_NEAREST);
            }

            OffscreenTextures.copyDepth(this.texture, depthGpu, 0, 0);

            return true;
        }

        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int depth = main.getDepthTexture() instanceof GlTexture nativeDepth ? nativeDepth.glId() : 0;
        int width = main.width;
        int height = main.height;
        IrisDepthBridge.SceneDepth iris = BBSRendering.isIrisShadersEnabled() ? IrisDepthBridge.sceneDepth() : null;

        if (iris != null)
        {
            depth = iris.texture();
            width = iris.width();
            height = iris.height();
        }

        if (depth <= 0 || width <= 0 || height <= 0)
        {
            return false;
        }

        try (RenderPassState state = new RenderPassState(true))
        {
            if (this.source == null)
            {
                this.source = new Framebuffer();
            }

            this.source.bind();
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
            GL11.glDrawBuffer(GL11.GL_NONE);
            GL11.glReadBuffer(GL11.GL_NONE);
            GlState._viewport(0, 0, width, height);
            this.texture = PostProcessShaderHelper.captureCurrentDepth(this.texture);

            return this.texture != null;
        }
    }

    void delete()
    {
        if (this.texture != null)
        {
            this.texture.delete();
            this.texture = null;
        }

        if (this.source != null)
        {
            this.source.delete();
            this.source = null;
        }
    }
}
