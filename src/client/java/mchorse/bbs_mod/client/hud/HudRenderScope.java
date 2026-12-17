package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Extends the shared offscreen state guard with HUD projection and clear color. */
public final class HudRenderScope implements AutoCloseable
{
    private final PoseStack matrices;
    private final ProjectionType projectionType = RenderSystem.getProjectionType();
    private final Matrix4f projection = new Matrix4f(BBSRendering.getProjectionMatrix());
    private final float[] clearColor = new float[4];
    private final RenderPassState state = new RenderPassState();

    public HudRenderScope()
    {
        this(null);
    }

    public HudRenderScope(PoseStack matrices)
    {
        this.matrices = matrices;
        RenderSystem.getModelViewStack().pushMatrix().identity();
        if (this.matrices != null)
        {
            this.matrices.pushPose();
            this.matrices.setIdentity();
        }
        if (GlState.isOpenGl())
        {
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, this.clearColor);
        }
    }

    public void bindSurface(Framebuffer surface)
    {
        surface.apply();
    }

    public void restoreTarget()
    {
        if (GlState.isOpenGl())
        {
            GlState._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.state.draw);
            GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.state.read);
        }
        else
        {
            Framebuffer.unbindCurrent();
        }
        this.state.restoreViewport();
        BBSRendering.setProjectionMatrix(this.projection, this.projectionType);
    }

    @Override
    public void close()
    {
        if (this.matrices != null)
        {
            this.matrices.popPose();
        }
        RenderSystem.getModelViewStack().popMatrix();
        this.state.close();
        BBSRendering.setProjectionMatrix(this.projection, this.projectionType);
        if (GlState.isOpenGl())
        {
            GL11.glClearColor(this.clearColor[0], this.clearColor[1], this.clearColor[2], this.clearColor[3]);
        }
    }
}
