package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.platform.HudMatrices;
import mchorse.bbs_mod.platform.ProjectionKind;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Extends the shared offscreen state guard with HUD projection and clear color. */
public final class HudRenderScope implements AutoCloseable
{
    private static final ThreadLocal<Framebuffer> SURFACE = new ThreadLocal<>();

    private final Framebuffer previousSurface = SURFACE.get();
    private final HudMatrices matrices;
    private final ProjectionKind kind = ProjectionKind.current();
    private final Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
    private final float[] color = RenderSystem.getShaderColor().clone();
    private final float[] clearColor = new float[4];
    private final RenderPassState state = new RenderPassState();
    private final Vector3f light0 = RenderSystem.shaderLightDirections[0];
    private final Vector3f light1 = RenderSystem.shaderLightDirections[1];

    /** Binds again the picture the HUD is drawn into, after the game bound its own target. */
    public static void rebindSurface()
    {
        Framebuffer surface = SURFACE.get();

        if (surface != null)
        {
            surface.apply();
        }
    }

    /** @param matrices the ones of the interface, or {@code null} */
    public HudRenderScope(PoseStack matrices)
    {
        this.matrices = new HudMatrices(matrices);

        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, this.clearColor);
    }

    public void bindSurface(Framebuffer surface)
    {
        SURFACE.set(surface);
        surface.apply();
    }

    private void restoreSurface()
    {
        if (this.previousSurface == null)
        {
            SURFACE.remove();
        }
        else
        {
            SURFACE.set(this.previousSurface);
        }
    }

    public void restoreTarget()
    {
        this.restoreSurface();
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.state.draw);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.state.read);
        this.state.restoreViewport();
        this.kind.set(this.projection);
    }

    @Override
    public void close()
    {
        this.restoreSurface();
        this.matrices.close();
        this.state.close();
        this.kind.set(this.projection);
        RenderSystem.setShaderColor(this.color[0], this.color[1], this.color[2], this.color[3]);
        RenderSystem.clearColor(this.clearColor[0], this.clearColor[1], this.clearColor[2], this.clearColor[3]);
        RenderSystem.setShaderLights(this.light0, this.light1);
    }
}
