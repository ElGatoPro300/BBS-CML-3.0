package mchorse.bbs_mod.graphics;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** The state the next draws are made with. The values are the numbers of OpenGL. It goes through the game, which remembers what is set. */
public final class GlState
{
    private GlState()
    {}

    public static void enableBlend()
    {
        RenderSystem.enableBlend();
    }

    public static void disableBlend()
    {
        RenderSystem.disableBlend();
    }

    public static void blendFunc(int source, int destination)
    {
        RenderSystem.blendFunc(source, destination);
    }

    public static void blendFuncSeparate(int sourceColor, int destinationColor, int sourceAlpha, int destinationAlpha)
    {
        RenderSystem.blendFuncSeparate(sourceColor, destinationColor, sourceAlpha, destinationAlpha);
    }

    public static void defaultBlendFunc()
    {
        RenderSystem.defaultBlendFunc();
    }

    public static void enableDepthTest()
    {
        RenderSystem.enableDepthTest();
    }

    public static void disableDepthTest()
    {
        RenderSystem.disableDepthTest();
    }

    public static void depthFunc(int function)
    {
        RenderSystem.depthFunc(function);
    }

    public static void depthMask(boolean write)
    {
        RenderSystem.depthMask(write);
    }

    /** Writes the depth or not whatever the program says, until {@link #depthMask} is set. In these versions a program says nothing. */
    public static void writeDepth(boolean write)
    {
        depthMask(write);
    }

    public static void enableCull()
    {
        RenderSystem.enableCull();
    }

    public static void disableCull()
    {
        RenderSystem.disableCull();
    }

    public static void colorMask(boolean red, boolean green, boolean blue, boolean alpha)
    {
        RenderSystem.colorMask(red, green, blue, alpha);
    }

    public static void polygonOffset(float factor, float units)
    {
        RenderSystem.polygonOffset(factor, units);
    }

    public static void enablePolygonOffset()
    {
        RenderSystem.enablePolygonOffset();
    }

    public static void disablePolygonOffset()
    {
        RenderSystem.disablePolygonOffset();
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
        RenderSystem.enableScissor(x, y, width, height);
    }

    public static void disableScissor()
    {
        RenderSystem.disableScissor();
    }

    public static void viewport(int x, int y, int width, int height)
    {
        RenderSystem.viewport(x, y, width, height);
    }

    public static void clearColor(float red, float green, float blue, float alpha)
    {
        RenderSystem.clearColor(red, green, blue, alpha);
    }

    public static void activeTexture(int unit)
    {
        RenderSystem.activeTexture(unit);
    }

    public static void bindTexture(int texture)
    {
        RenderSystem.bindTexture(texture);
    }

    public static void texParameter(int target, int parameter, int value)
    {
        RenderSystem.texParameter(target, parameter, value);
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
        GL30.glColorMaski(attachment, red, green, blue, alpha);
    }

    public static void enableBlend(int attachment)
    {
        GL30.glEnablei(GL11.GL_BLEND, attachment);
    }

    public static void disableBlend(int attachment)
    {
        GL30.glDisablei(GL11.GL_BLEND, attachment);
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

    public static int viewportHeight()
    {
        return GlStateManager.Viewport.height();
    }

    /** Runs something in the thread that draws, as soon as it can. */
    public static void later(Runnable task)
    {
        RenderSystem.recordRenderCall(task::run);
    }
}
