package mchorse.bbs_mod.forms.renderers.outline.geometry;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/** The state that the shell passes change, to put back when they are done. */
record OutlineGlState(boolean cull, boolean blend, boolean depthTest, int depthFunc, boolean depthMask)
{
    static OutlineGlState capture()
    {
        return new OutlineGlState(
            GL11.glIsEnabled(GL11.GL_CULL_FACE),
            GL11.glIsEnabled(GL11.GL_BLEND),
            GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
            GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
            GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK)
        );
    }

    void restore()
    {
        if (this.cull)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        if (this.blend)
        {
            RenderSystem.enableBlend();
        }
        else
        {
            RenderSystem.disableBlend();
        }

        if (this.depthTest)
        {
            RenderSystem.enableDepthTest();
        }
        else
        {
            RenderSystem.disableDepthTest();
        }

        RenderSystem.depthFunc(this.depthFunc);
        RenderSystem.depthMask(this.depthMask);
    }
}
