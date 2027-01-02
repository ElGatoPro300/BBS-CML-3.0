package mchorse.bbs_mod.graphics;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The state of OpenGL the drawing sets. The game keeps its own copy of it, which skips what is already set: all of it goes through here, so
 * the copy is never behind.
 *
 * <p>Since 1.21.5 the game sets it by pipeline, and its copy is the one of its backend.</p>
 */
public final class GlState
{
    private GlState()
    {}

    public static void enableBlend()
    {
        GlStateManager._enableBlend();
    }

    public static void disableBlend()
    {
        GlStateManager._disableBlend();
    }

    public static void blendFunc(int source, int destination)
    {
        GlStateManager._blendFuncSeparate(source, destination, source, destination);
    }

    public static void blendFuncSeparate(int sourceColor, int destinationColor, int sourceAlpha, int destinationAlpha)
    {
        GlStateManager._blendFuncSeparate(sourceColor, destinationColor, sourceAlpha, destinationAlpha);
    }

    public static void defaultBlendFunc()
    {
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    public static void enableDepthTest()
    {
        GlStateManager._enableDepthTest();
    }

    public static void disableDepthTest()
    {
        GlStateManager._disableDepthTest();
    }

    public static void depthFunc(int function)
    {
        GlStateManager._depthFunc(function);
    }

    public static void depthMask(boolean write)
    {
        GlStateManager._depthMask(write);
    }

    /** Writes the depth or not whatever the program says, until {@link #depthMask} is set. In these versions a program says nothing. */
    public static void writeDepth(boolean write)
    {
        depthMask(write);
    }

    public static void enableCull()
    {
        GlStateManager._enableCull();
    }

    public static void disableCull()
    {
        GlStateManager._disableCull();
    }

    /** @param mask a bit for each channel: red, green, blue and alpha */
    public static void colorMask(int mask)
    {
        GlStateManager._colorMask(mask);
    }

    public static void colorMask(boolean red, boolean green, boolean blue, boolean alpha)
    {
        GlStateManager._colorMask((red ? 1 : 0) | (green ? 2 : 0) | (blue ? 4 : 0) | (alpha ? 8 : 0));
    }

    public static void polygonOffset(float factor, float units)
    {
        GlStateManager._polygonOffset(factor, units);
    }

    public static void enablePolygonOffset()
    {
        GlStateManager._enablePolygonOffset();
    }

    public static void disablePolygonOffset()
    {
        GlStateManager._disablePolygonOffset();
    }

    /** Turns it on or off without forgetting its place. */
    public static void switchScissor(boolean on)
    {
        if (on)
        {
            GlStateManager._enableScissorTest();
        }
        else
        {
            GlStateManager._disableScissorTest();
        }
    }

    public static void enableScissor(int x, int y, int width, int height)
    {
        GlStateManager._enableScissorTest();
        GlStateManager._scissorBox(x, y, width, height);
    }

    public static void scissorBox(int x, int y, int width, int height)
    {
        GlStateManager._scissorBox(x, y, width, height);
    }

    public static void disableScissor()
    {
        GlStateManager._disableScissorTest();
        RenderSystem.disableScissorForRenderTypeDraws();
    }

    public static void viewport(int x, int y, int width, int height)
    {
        GlStateManager._viewport(x, y, width, height);
    }

    public static void clearColor(float red, float green, float blue, float alpha)
    {
        GL11.glClearColor(red, green, blue, alpha);
    }

    /** @param unit with {@code GL_TEXTURE0} added */
    public static void activeTexture(int unit)
    {
        GlStateManager._activeTexture(unit);
    }

    public static void bindTexture(int texture)
    {
        GlStateManager._bindTexture(texture);
    }

    public static void texParameter(int target, int parameter, int value)
    {
        GlStateManager._texParameter(target, parameter, value);
    }

    public static void bindFramebuffer(int target, int framebuffer)
    {
        GlStateManager._glBindFramebuffer(target, framebuffer);
    }

    /**
     * Binds it also when the game thinks that it is there already, for what can be bound behind its back: a direct call, or another mod.
     * Only through the game it would skip it, and only directly it would skip its own next one.
     */
    public static void rebindTexture(int texture)
    {
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        bindTexture(texture);
    }

    /** As {@link #rebindTexture(int)}. */
    public static void rebindFramebuffer(int target, int framebuffer)
    {
        GL30.glBindFramebuffer(target, framebuffer);
        bindFramebuffer(target, framebuffer);
    }

    /** As {@link #rebindTexture(int)}, with the offset that the depth is drawn with. */
    public static void clearPolygonOffset()
    {
        GL11.glPolygonOffset(0F, 0F);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        polygonOffset(0F, 0F);
        disablePolygonOffset();
    }

    public static void useProgram(int program)
    {
        GlStateManager._glUseProgram(program);
    }

    /** @param attachment the one of the framebuffer, as the rest of these */
    public static void colorMask(int attachment, boolean red, boolean green, boolean blue, boolean alpha)
    {
        GlStateManager._colorMask(attachment, (red ? 1 : 0) | (green ? 2 : 0) | (blue ? 4 : 0) | (alpha ? 8 : 0));
    }

    public static void colorMask(int attachment, int mask)
    {
        GlStateManager._colorMask(attachment, mask);
    }

    public static void enableBlend(int attachment)
    {
        GlStateManager._enableBlend(attachment);
    }

    public static void disableBlend(int attachment)
    {
        GlStateManager._disableBlend(attachment);
    }

    public static void pixelStore(int parameter, int value)
    {
        GlStateManager._pixelStore(parameter, value);
    }

    public static int genTexture()
    {
        return GlStateManager._genTexture();
    }

    public static void deleteTexture(int texture)
    {
        GlStateManager._deleteTexture(texture);
    }

    /** The height of the area that is drawn in, in pixels. */
    public static int viewportHeight()
    {
        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        return viewport[3];
    }

    /** Runs something in the render thread: at once when it is the one that asks, before the next frame otherwise. */
    public static void later(Runnable task)
    {
        Minecraft.getInstance().execute(task);
    }
}
