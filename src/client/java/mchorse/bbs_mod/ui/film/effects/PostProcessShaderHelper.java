package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.util.Map;

/**
 * Shared RenderPearl helper for fullscreen post-processing shader passes.
 */
public final class PostProcessShaderHelper
{
    public static Texture captureFramebuffer(RenderTarget fb, Texture tempTex)
    {
        int fbW = fb.width;
        int fbH = fb.height;

        if (tempTex == null)
        {
            tempTex = new Texture();
            tempTex.setFormat(TextureFormat.RGBA_U8);
            tempTex.setFilter(GL11.GL_LINEAR);
            tempTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
        }

        if (tempTex.width != fbW || tempTex.height != fbH)
        {
            tempTex.setSize(fbW, fbH);
        }

        if (!GlState.isOpenGl())
        {
            GpuDevice device = RenderSystem.tryGetDevice();
            GpuTexture src = fb.getColorTexture();
            GpuTexture dst = tempTex.getGpuTexture();

            if (device != null && src != null && !src.isClosed() && dst != null && !dst.isClosed())
            {
                device.createCommandEncoder().copyTextureToTexture(src, dst, 0, 0, 0, 0, 0, fbW, fbH);
            }

            return tempTex;
        }

        GlState._activeTexture(GL13.GL_TEXTURE0);
        int target = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target);
        tempTex.bind();
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, fbW, fbH);
        tempTex.unbind();
        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);

        return tempTex;
    }

    /** Copies the current viewport's depth, or deletes the previous snapshot and returns null when the source has no usable depth. */
    public static Texture captureCurrentDepth(Texture depthTex)
    {
        if (!GlState.isOpenGl())
        {
            return depthTex;
        }

        int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int activeTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        int w = viewport[2];
        int h = viewport[3];

        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, drawFbo);
        boolean hasDepth = drawFbo != 0
            && GL30.glGetFramebufferAttachmentParameteri(GL30.GL_READ_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL11.GL_NONE
            && GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);

        if (w <= 0 || h <= 0 || !hasDepth)
        {
            if (depthTex != null)
            {
                depthTex.delete();
            }

            return null;
        }

        GlState._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        if (depthTex == null || depthTex.width != w || depthTex.height != h)
        {
            if (depthTex != null)
            {
                depthTex.delete();
            }

            depthTex = OffscreenTextures.create(w, h, TextureFormat.DEPTH_F24, GL11.GL_NEAREST);
        }

        OffscreenTextures.copyDepth(depthTex, drawFbo, viewport[0], viewport[1]);

        GlState._bindTexture(prevTex0);
        GlState._activeTexture(activeTex);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);

        return depthTex;
    }

    public static void drawFullscreenPass(RenderPipeline pipeline, int tex0, int tex1, int tex2)
    {
        if (pipeline == null)
        {
            return;
        }

        GlState._disableScissorTest();
        GlState._depthMask(false);
        GlState._disableDepthTest();
        GlState._disableCull();
        GlState._disableBlend(0);

        ShaderDrawScope.setShaderTexture(0, tex0);

        if (tex1 > 0)
        {
            ShaderDrawScope.setShaderTexture(1, tex1);
        }

        if (tex2 > 0)
        {
            ShaderDrawScope.setShaderTexture(2, tex2);
        }

        FullscreenPass.draw(pipeline, BBSShaders.getProgram(pipeline));

        if (tex2 > 0)
        {
            ShaderDrawScope.setShaderTexture(2, 0);
        }

        if (tex1 > 0)
        {
            ShaderDrawScope.setShaderTexture(1, 0);
        }

        ShaderDrawScope.setShaderTexture(0, 0);
        GlState._enableBlend(0);
    }

    public static void setColorUniform(UniformBlock block, String field, Map<String, Integer> colorValues, String key, int defaultColor)
    {
        int c = colorValues != null && colorValues.containsKey(key) ? colorValues.get(key) : defaultColor;
        float r = ((c >> 16) & 0xFF) / 255F;
        float g = ((c >> 8) & 0xFF) / 255F;
        float b = (c & 0xFF) / 255F;

        block.set(field, r, g, b);
    }

    private PostProcessShaderHelper()
    {}
}
