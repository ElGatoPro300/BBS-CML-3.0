package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.RenderPassState;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Extends the shared offscreen state guard with HUD projection and clear color. */
public final class HudRenderScope implements AutoCloseable
{
    private final Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
    private final float[] color = RenderSystem.getShaderColor().clone();
    private final float[] clearColor = new float[4];
    private final RenderPassState state = new RenderPassState();
    private final Vector3f light0 = RenderSystem.shaderLightDirections[0];
    private final Vector3f light1 = RenderSystem.shaderLightDirections[1];

    public HudRenderScope()
    {
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, this.clearColor);
    }

    public void restoreTarget()
    {
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.state.draw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.state.read);
        this.state.restoreViewport();
        RenderSystem.setProjectionMatrix(this.projection, VertexSorting.ORTHOGRAPHIC_Z);
    }

    @Override
    public void close()
    {
        this.state.close();
        RenderSystem.setProjectionMatrix(this.projection, VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.setShaderColor(this.color[0], this.color[1], this.color[2], this.color[3]);
        RenderSystem.clearColor(this.clearColor[0], this.clearColor[1], this.clearColor[2], this.clearColor[3]);
        RenderSystem.setShaderLights(this.light0, this.light1);
    }
}
