package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GlOverrides;
import mchorse.bbs_mod.graphics.GlState;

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
        if (!GlState.isOpenGl())
        {
            /* The other backends keep the blend and the depth function of the pass as overrides of GlState */
            GlOverrides overrides = GlOverrides.capture();

            return overrides::restore;
        }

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
                GlState._enableBlend(0);
            }
            else
            {
                GlState._disableBlend(0);
            }

            GlState._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            GlState._depthMask(depthMask);
            GlState._depthFunc(depthFunc);
        };
    }
}
