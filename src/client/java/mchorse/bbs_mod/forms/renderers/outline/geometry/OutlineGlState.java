package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.graphics.GlOverrides;
import mchorse.bbs_mod.graphics.GlState;

import org.lwjgl.opengl.GL11;

/**
 * The state that the shell passes change, to put back when they are done: what the driver has on OpenGL, the overrides of
 * {@link GlState} on the other backends ({@code overrides}, null on OpenGL).
 */
record OutlineGlState(boolean cull, boolean blend, boolean depthTest, int depthFunc, boolean depthMask, boolean polygonOffset, float offsetFactor, float offsetUnits,
    GlOverrides overrides)
{
    static OutlineGlState capture()
    {
        if (!GlState.isOpenGl())
        {
            return new OutlineGlState(GlState.isCullEnabled(), false, false, 0, true, false, 0F, 0F, GlOverrides.capture());
        }

        return new OutlineGlState(
            GL11.glIsEnabled(GL11.GL_CULL_FACE),
            GL11.glIsEnabled(GL11.GL_BLEND),
            GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
            GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
            GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
            GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL),
            GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR),
            GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS),
            null
        );
    }

    void restore()
    {
        if (this.overrides != null)
        {
            this.overrides.restore();

            return;
        }

        if (this.cull)
        {
            GlState._enableCull();
        }
        else
        {
            GlState._disableCull();
        }

        if (this.blend)
        {
            GlState._enableBlend(0);
        }
        else
        {
            GlState._disableBlend(0);
        }

        if (this.depthTest)
        {
            GlState._enableDepthTest();
        }
        else
        {
            GlState._disableDepthTest();
        }

        GlState._depthFunc(this.depthFunc);
        GlState._depthMask(this.depthMask);

        /* The draws that run in between (the forms drawn into a mask) switch the push of the outline behind its image off when they finish: without it the shell comes out over the image */
        if (this.polygonOffset)
        {
            GlState._enablePolygonOffset();
        }
        else
        {
            GlState._disablePolygonOffset();
        }

        GlState._polygonOffset(this.offsetFactor, this.offsetUnits);
    }
}
