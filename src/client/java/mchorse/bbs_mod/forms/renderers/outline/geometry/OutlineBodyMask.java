package mchorse.bbs_mod.forms.renderers.outline.geometry;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/**
 * The silhouette of the body of a form, in a texture of the size of the frame: the alpha is set where the body covers the pixel. A
 * luminous outline drawn after the shader pack composed the frame discards its fragments where the mask is set, which is what the
 * body does when it is drawn over the outline in the normal order (the faces of the outline that sit in front of another part, under
 * the head, are hidden): the body is already in the image by then, so the mask stands for it. No stencil: a texture the own program
 * reads by the screen coordinate. Render thread only.
 */
public final class OutlineBodyMask
{
    private static int framebuffer;
    private static int texture;
    private static int width;
    private static int height;
    /** Whether the body is being drawn into the mask (see {@link #drawing()}). */
    private static boolean drawing;

    private OutlineBodyMask()
    {}

    /**
     * @return whether the body is being drawn into the mask: the program of the body, once bound, leaves the color mask of the GL at nothing (found in the
     *         log: 0000 as the draw starts, 1111 just before), so the draw sets it again on the GL itself after binding it
     */
    public static boolean drawing()
    {
        return drawing;
    }

    /**
     * Clears the mask, runs a draw into it (the body, in flat white, with the matrices of the queued entry) and puts the framebuffer, the
     * viewport and the state back.
     *
     * @return the id of the texture of the mask, or 0 when it could not be made (then the outline is drawn with no mask)
     */
    public static int render(Runnable body)
    {
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

        if (!ensure(main.textureWidth, main.textureHeight))
        {
            return 0;
        }

        int previous = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        OutlineGlState saved = OutlineGlState.capture();

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        try
        {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            RenderSystem.colorMask(true, true, true, true);

            /* The cache of the game says the color mask is on already while the GL holds the one a shader pack set (nothing), so the call above does nothing: set it on the GL itself */
            GL11.glColorMask(true, true, true, true);
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            RenderSystem.disableBlend();
            GL11.glClearColor(0F, 0F, 0F, 0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            /* The fog fades the alpha of the body with the distance: the silhouette is the same at any distance */
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.setShaderFogEnd(Float.MAX_VALUE);

            drawing = true;

            try
            {
                body.run();
            }
            finally
            {
                drawing = false;
            }
        }
        finally
        {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previous);
            GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);

            if (scissor)
            {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }

            saved.restore();
        }

        return texture;
    }

    /** Makes the texture and the framebuffer of the mask for a size, or keeps the ones it has. */
    private static boolean ensure(int w, int h)
    {
        if (w <= 0 || h <= 0)
        {
            return false;
        }

        if (framebuffer != 0 && width == w && height == h)
        {
            return true;
        }

        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int previousFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        if (framebuffer != 0)
        {
            GL30.glDeleteFramebuffers(framebuffer);
            GL11.glDeleteTextures(texture);
        }

        texture = GL11.glGenTextures();
        framebuffer = GL30.glGenFramebuffers();
        width = w;
        height = h;

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);

        boolean complete = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFramebuffer);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);

        if (!complete)
        {
            GL30.glDeleteFramebuffers(framebuffer);
            GL11.glDeleteTextures(texture);
            framebuffer = 0;
            texture = 0;
        }

        return complete;
    }
}
