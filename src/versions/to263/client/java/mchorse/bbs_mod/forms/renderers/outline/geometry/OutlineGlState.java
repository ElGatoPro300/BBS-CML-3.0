package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.graphics.GlState;

import org.lwjgl.opengl.GL11;

/** The state that the shell passes change, to put back when they are done. */
record OutlineGlState(boolean cull, boolean blend, boolean depthTest, int depthFunc, boolean depthMask, boolean polygonOffset, float offsetFactor, float offsetUnits)
{
    static OutlineGlState capture()
    {
        return new OutlineGlState(
            GL11.glIsEnabled(GL11.GL_CULL_FACE),
            GL11.glIsEnabled(GL11.GL_BLEND),
            GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
            GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
            GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
            GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL),
            GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR),
            GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS)
        );
    }

    void restore()
    {
        if (this.cull)
        {
            GlState.enableCull();
        }
        else
        {
            GlState.disableCull();
        }

        if (this.blend)
        {
            GlState.enableBlend();
        }
        else
        {
            GlState.disableBlend();
        }

        if (this.depthTest)
        {
            GlState.enableDepthTest();
        }
        else
        {
            GlState.disableDepthTest();
        }

        GlState.depthFunc(this.depthFunc);
        GlState.depthMask(this.depthMask);

        /* The draws that run in between (the forms drawn into a mask) switch the push of the outline behind its image off when they finish: without it the shell comes out over the image */
        if (this.polygonOffset)
        {
            GlState.enablePolygonOffset();
        }
        else
        {
            GlState.disablePolygonOffset();
        }

        GlState.polygonOffset(this.offsetFactor, this.offsetUnits);
    }
}
