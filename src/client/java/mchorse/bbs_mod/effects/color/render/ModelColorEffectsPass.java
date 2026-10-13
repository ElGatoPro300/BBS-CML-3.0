package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.RenderPassState;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Grades albedo before the existing model shader; Iris still owns lighting and shadows. */
public final class ModelColorEffectsPass
{
    public static void render(ColorEffects effects, boolean picking, Runnable geometry)
    {
        render(effects, SurfaceColor.DISABLED, 0, picking, geometry);
    }

    public static void renderSurface(SurfaceColor surface, int mode, Runnable geometry)
    {
        render(ColorEffects.DEFAULT, surface, mode, false, geometry);
    }

    private static void render(ColorEffects effects, SurfaceColor surface, int mode, boolean picking, Runnable geometry)
    {
        if (picking || (effects.isNeutral() && surface.intensity() == 0F)
            || BBSRendering.isIrisShadowPass())
        {
            geometry.run();

            return;
        }

        FramebufferPool pool = BBSModClient.getFramebuffers().getColorEffectFramebuffers();
        Framebuffer target = null;

        try (RenderPassState state = new RenderPassState())
        {
            int source = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(source);
            ColorTextureSampling sampling = new ColorTextureSampling();

            if (sampling.width <= 0 || sampling.height <= 0)
            {
                state.restore();
                geometry.run();

                return;
            }

            target = pool.get(sampling.width, sampling.height);
            Framebuffer output = target;

            BBSRendering.renderOffscreen(() -> grade(source, output, sampling, effects, surface, mode));
            state.restore();
            GlStateManager._bindTexture(target.getMainTexture().id);
            geometry.run();
        }
        finally
        {
            if (target != null)
            {
                pool.release(target);
            }
        }
    }

    private static void grade(int source, Framebuffer target, ColorTextureSampling sampling,
        ColorEffects effects, SurfaceColor surface, int mode)
    {
        GlProgram shader = BBSShaders.getColorEffects();

        target.apply();
        GlStateManager._disableScissorTest();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableBlend();
        GlStateManager._disableCull();
        GlStateManager._colorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
        GL11.glDisable(GL11.GL_DITHER);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(source);
        if (shader != null && shader.getProgramId() > 0)
        {
            BBSShaders.withProgram(shader, prog ->
            {
                int adjLoc = GL20.glGetUniformLocation(prog.getProgramId(), "Adjustments");
                if (adjLoc >= 0)
                {
                    GL20.glUniform4f(adjLoc, effects.brightness(), effects.contrast(), effects.hue() / 360F, effects.saturation());
                }
            });
        }
        SurfaceColor tint = mode == 0 ? effects.paint() : surface;
        BBSShaders.uniform(shader, "SurfaceTint", tint.red(), tint.green(), tint.blue(), tint.intensity());
        BBSShaders.uniformInt(shader, "SurfaceMode", mode);
        FullscreenPass.draw(BBSShaders.getColorEffectsLayer());
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        sampling.apply(target.getMainTexture());
    }

    private ModelColorEffectsPass()
    {}
}
