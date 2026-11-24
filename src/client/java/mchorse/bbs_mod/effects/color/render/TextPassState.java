package mchorse.bbs_mod.effects.color.render;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * The blending and depth state a colour pass sets for a redraw (a glow adds light, a darkening multiplies it). The text
 * layers of vanilla set their own state when they start drawing, after the pass set its own, so the state is read
 * before the text is queued and put back by the hook of the layer.
 */
public final class TextPassState
{
    private TextPassState()
    {}

    /** @return what puts back the state of the pass that is running now */
    public static Runnable capture()
    {
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);

        return () ->
        {
            if (blend)
            {
                GlStateManager._enableBlend(0);
            }
            else
            {
                GlStateManager._disableBlend(0);
            }

            GlStateManager._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            GlStateManager._depthMask(depthMask);
            GlStateManager._depthFunc(depthFunc);
        };
    }
}
