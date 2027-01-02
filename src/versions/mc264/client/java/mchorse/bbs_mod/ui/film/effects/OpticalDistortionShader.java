package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Dedicated post-processing pass for optical & UV distortion effects:
 * Lens Distortion/Sharpen, Spectral Chromatic Aberration, Radial Blur, VHS, Rain, and Heat.
 */
public class OpticalDistortionShader
{
    private static final List<String> ACTIVE_KEYS = List.of(
        EffectsClip.ABERRATION_STRENGTH, EffectsClip.LENS_DISTORTION, EffectsClip.LENS_SHARPEN,
        EffectsClip.VHS_STRENGTH, EffectsClip.BLUR_RADIAL, EffectsClip.RAIN_STRENGTH, EffectsClip.HEAT_STRENGTH
    );

    public boolean apply(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty() || PostProcessPipelines.opticalDistortionPipeline == null)
        {
            return false;
        }

        boolean active = false;

        for (String id : ACTIVE_KEYS)
        {
            if (Math.abs(values.getOrDefault(id, 0D)) > 0.000001D)
            {
                active = true;
                break;
            }
        }

        if (!active)
        {
            return false;
        }

        Texture screenTex = screenCapture.get();
        UniformBlock block = PostProcessPipelines.OPTICAL_DISTORTION;

        block.set("u_time", values.getOrDefault("effects.time", 0D).floatValue());

        block.set("u_lensDistortion", values.getOrDefault(EffectsClip.LENS_DISTORTION, 0D).floatValue());
        block.set("u_lensRadiusX", values.getOrDefault(EffectsClip.LENS_RADIUS_X, 1D).floatValue());
        block.set("u_lensRadiusY", values.getOrDefault(EffectsClip.LENS_RADIUS_Y, 1D).floatValue());
        block.set("u_lensHardness", values.getOrDefault(EffectsClip.LENS_HARDNESS, 1D).floatValue());
        block.set("u_lensSharpen", values.getOrDefault(EffectsClip.LENS_SHARPEN, 0D).floatValue());

        block.set("u_aberration", values.getOrDefault(EffectsClip.ABERRATION_STRENGTH, 0D).floatValue());
        block.set("u_aberrationAngle", values.getOrDefault(EffectsClip.ABERRATION_ANGLE, 0D).floatValue());
        block.set("u_aberrationDirectional", values.getOrDefault(EffectsClip.ABERRATION_DIRECTIONAL, 0D).floatValue());
        block.set("u_aberrationRadius", values.getOrDefault(EffectsClip.ABERRATION_RADIUS, 1D).floatValue());
        block.set("u_aberrationHardness", values.getOrDefault(EffectsClip.ABERRATION_HARDNESS, 1D).floatValue());
        block.set("u_aberrationBalance", values.getOrDefault(EffectsClip.ABERRATION_BALANCE, 0D).floatValue());
        block.set("u_aberrationCenter", 0.5F, 0.5F);
        block.set("u_aberrationGreen", values.getOrDefault(EffectsClip.ABERRATION_GREEN, 0D).floatValue());
        block.set("u_aberrationSpectrum", values.getOrDefault(EffectsClip.ABERRATION_SPECTRUM, 0D).floatValue());

        block.set("u_vhs", values.getOrDefault(EffectsClip.VHS_STRENGTH, 0D).floatValue());
        block.set("u_radialBlur", values.getOrDefault(EffectsClip.BLUR_RADIAL, 0D).floatValue());
        block.set("u_rain", values.getOrDefault(EffectsClip.RAIN_STRENGTH, 0D).floatValue());
        block.set("u_heatStrength", values.getOrDefault(EffectsClip.HEAT_STRENGTH, 0D).floatValue());
        block.set("u_heatSpeed", values.getOrDefault(EffectsClip.HEAT_SPEED, 1D).floatValue());
        block.set("u_heatScale", values.getOrDefault(EffectsClip.HEAT_SCALE, 10D).floatValue());

        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.opticalDistortionPipeline, screenTex.id, 0, 0);

        return true;
    }

    public void delete()
    {}
}
