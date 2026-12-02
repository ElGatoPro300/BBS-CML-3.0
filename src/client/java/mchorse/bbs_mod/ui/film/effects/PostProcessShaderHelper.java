package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;

import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Shared OpenGL helper for fullscreen post-processing shader passes.
 */
public final class PostProcessShaderHelper
{
    public static int compileProgram(String vertexShaderName, String fragmentShaderName)
    {
        int vs = compileShader(GL20.GL_VERTEX_SHADER, readShaderSource(vertexShaderName));
        int fs = compileShader(GL20.GL_FRAGMENT_SHADER, readShaderSource(fragmentShaderName));

        if (vs == 0 || fs == 0)
        {
            if (vs != 0)
            {
                GL20.glDeleteShader(vs);
            }
            if (fs != 0)
            {
                GL20.glDeleteShader(fs);
            }

            return 0;
        }

        int program = GL20.glCreateProgram();

        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        GL20.glBindAttribLocation(program, 0, "a_pos");
        GL20.glBindAttribLocation(program, 1, "a_uv");
        GL20.glLinkProgram(program);

        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            LoggerFactory.getLogger(PostProcessShaderHelper.class).error(
                "Post-process shader link failed ({} / {}): {}",
                vertexShaderName,
                fragmentShaderName,
                GL20.glGetProgramInfoLog(program)
            );
            GL20.glDeleteProgram(program);

            return 0;
        }

        return program;
    }

    public static int compileShader(int type, String src)
    {
        int id = GL20.glCreateShader(type);

        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);

        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            LoggerFactory.getLogger(PostProcessShaderHelper.class).error(
                "Post-process shader compilation failed: {}",
                GL20.glGetShaderInfoLog(id)
            );
            GL20.glDeleteShader(id);

            return 0;
        }

        return id;
    }

    public static String readShaderSource(String name)
    {
        try (InputStream stream = PostProcessShaderHelper.class.getResourceAsStream("/assets/bbs/shaders/core/" + name))
        {
            if (stream == null)
            {
                throw new IOException(name);
            }

            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch (IOException exception)
        {
            LoggerFactory.getLogger(PostProcessShaderHelper.class).error("Unable to load post-process shader {}", name, exception);

            return "";
        }
    }

    public static int[] createFullscreenQuad()
    {
        float[] quad = new float[]
        {
            -1F, -1F,  0F, 0F,
             1F, -1F,  1F, 0F,
             1F,  1F,  1F, 1F,
            -1F, -1F,  0F, 0F,
             1F,  1F,  1F, 1F,
            -1F,  1F,  0F, 1F,
        };

        FloatBuffer buffer = MemoryUtil.memAllocFloat(quad.length);

        buffer.put(quad).flip();

        int vao = GL30.glGenVertexArrays();
        int vbo = GL15.glGenBuffers();

        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_STATIC_DRAW);

        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0L);

        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2L * Float.BYTES);

        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);

        MemoryUtil.memFree(buffer);

        return new int[] {vao, vbo};
    }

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

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int target = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target);
        tempTex.bind();

        if (tempTex.width != fbW || tempTex.height != fbH)
        {
            tempTex.setSize(fbW, fbH);
        }

        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, fbW, fbH);
        tempTex.unbind();
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);

        return tempTex;
    }

    /** Copies the current viewport's depth, or deletes the previous snapshot and returns null when the source has no usable depth. */
    public static Texture captureCurrentDepth(Texture depthTex)
    {
        int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int activeTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        int w = viewport[2];
        int h = viewport[3];

        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, drawFbo);
        boolean hasDepth = drawFbo != 0
            && GL30.glGetFramebufferAttachmentParameteri(GL30.GL_READ_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL11.GL_NONE
            && GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);

        if (w <= 0 || h <= 0 || !hasDepth)
        {
            if (depthTex != null)
            {
                depthTex.delete();
            }

            return null;
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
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

        GlStateManager._bindTexture(prevTex0);
        GlStateManager._activeTexture(activeTex);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);

        return depthTex;
    }

    public static void drawFullscreenQuad(int vao, Texture boundTexture)
    {
        GlStateManager._disableScissorTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._disableBlend(0);

        drawQuad(vao);
        GlStateManager._glUseProgram(0);
        boundTexture.unbind();
        GlStateManager._enableBlend(0);
    }

    static void drawQuad(int vao)
    {
        /* Native GUI samplers can require mipmaps that scene and depth copies do not have. */
        int[] samplers = new int[3];
        for (int i = 0; i < samplers.length; i++)
        {
            samplers[i] = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, i);
            GL33.glBindSampler(i, 0);
        }

        try
        {
            GL30.glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            GL30.glBindVertexArray(0);
        }
        finally
        {
            for (int i = 0; i < samplers.length; i++)
            {
                GL33.glBindSampler(i, samplers[i]);
            }
        }

    }

    public static void uploadColorUniform(int location, Map<String, Integer> colorValues, String key, int defaultColor)
    {
        if (location == -1)
        {
            return;
        }

        int c = colorValues != null && colorValues.containsKey(key) ? colorValues.get(key) : defaultColor;
        float r = ((c >> 16) & 0xFF) / 255F;
        float g = ((c >> 8) & 0xFF) / 255F;
        float b = (c & 0xFF) / 255F;

        GL20.glUniform3f(location, r, g, b);
    }

    private PostProcessShaderHelper()
    {}
}
