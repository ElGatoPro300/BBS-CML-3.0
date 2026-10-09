package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.gl.ShaderProgram;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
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
            || !BBSSettings.modelColorEffectsEnabled.get() || BBSRendering.isIrisShadowPass())
        {
            geometry.run();

            return;
        }

        FramebufferPool pool = BBSModClient.getFramebuffers().getColorEffectFramebuffers();
        Framebuffer target = null;

        try (RenderPassState state = new RenderPassState())
        {
            int source = RenderSystem.getShaderTexture(0);

            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, source);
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
            RenderSystem.setShaderTexture(0, target.getMainTexture().id);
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
        ShaderProgram shader = BBSShaders.getColorEffects();

        target.apply();
        RenderSystem.disableScissor();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.colorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
        GL11.glDisable(GL11.GL_DITHER);
        RenderSystem.setShaderTexture(0, source);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, source);
        GlStateManager._bindTexture(source);
        shader.getUniform("Adjustments").set(effects.brightness(), effects.contrast(), effects.hue() / 360F, effects.saturation());
        SurfaceColor tint = mode == 0 ? effects.paint() : surface;
        shader.getUniform("SurfaceTint").set(tint.red(), tint.green(), tint.blue(), tint.intensity());
        shader.getUniform("SurfaceMode").set(mode);
        FullscreenPass.draw(shader);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        sampling.apply(target.getMainTexture());
    }

    private ModelColorEffectsPass()
    {}
}
