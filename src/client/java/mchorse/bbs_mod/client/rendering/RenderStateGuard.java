package mchorse.bbs_mod.client.rendering;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Puts back the GL state a form draw may have changed (blend, depth, culling, colour mask, shader colour),
 * for callers that draw a form inside someone else's render pass, such as an item in the hotbar: the form
 * pipeline leaves blend and the lightmap switched off, which the rest of that pass does not expect.
 */
public final class RenderStateGuard implements AutoCloseable
{
    private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    private final int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
    private final int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
    private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
    private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
    private final boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    private final boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final float[] shaderColor = RenderSystem.getShaderColor().clone();

    @Override
    public void close()
    {
        /* Through RenderSystem, never raw GL: its state cache must stay the truth or a later enableBlend is skipped. */
        if (this.blend)
        {
            RenderSystem.enableBlend();
        }
        else
        {
            RenderSystem.disableBlend();
        }

        RenderSystem.blendFuncSeparate(this.srcRgb, this.dstRgb, this.srcAlpha, this.dstAlpha);

        if (this.depthTest)
        {
            RenderSystem.enableDepthTest();
        }
        else
        {
            RenderSystem.disableDepthTest();
        }

        RenderSystem.depthMask(this.depthMask);
        RenderSystem.depthFunc(this.depthFunc);

        if (this.cull)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.setShaderColor(this.shaderColor[0], this.shaderColor[1], this.shaderColor[2], this.shaderColor[3]);
    }
}
