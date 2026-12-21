package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/** Grades albedo before the existing model shader; Iris still owns lighting and shadows. */
public final class ModelColorEffectsPass
{
    public static void render(ColorEffects effects, boolean picking, Runnable geometry)
    {
        render(effects, SurfaceColor.DISABLED, 0, picking, geometry);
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
            int source = ShaderDrawScope.getShaderTexture(0);

            ShaderDrawScope.setShaderTexture(0, source);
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
            ShaderDrawScope.setShaderTexture(0, target.getMainTexture().id);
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
        RenderPipeline shader = BBSShaders.getColorEffects();

        target.apply();
        GlState._disableScissorTest();
        GlState._disableDepthTest();
        GlState._disableBlend();
        GlState._disableCull();
        ShaderDrawScope.setShaderTexture(0, source);
        SurfaceColor tint = mode == 0 ? effects.paint() : surface;
        BBSUniforms.COLOR_EFFECTS.set("Adjustments", effects.brightness(), effects.contrast(), effects.hue() / 360F, effects.saturation());
        BBSUniforms.COLOR_EFFECTS.set("SurfaceTint", tint.red(), tint.green(), tint.blue(), tint.intensity());
        BBSUniforms.COLOR_EFFECTS.set("SurfaceMode", mode);
        FullscreenPass.draw(BBSShaders.getColorEffectsLayer());
        sampling.apply(target.getMainTexture());
    }

    private ModelColorEffectsPass()
    {}
}
