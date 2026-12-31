package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Unified single-pass Color Grading & Film Finish shader:
 * Exposure, White Balance, Lift/Gamma/Gain, Brightness/Contrast, Saturation/Vibrance, Hue,
 * Levels, 2-Color Gradient Colorize, Vignette, Film Grain, Vintage/Dust, and Light Leak.
 */
public class ColorGradeShader
{
    private static final List<String> ACTIVE_KEYS = List.of(
        EffectsClip.GRADE_EXPOSURE, EffectsClip.GRADE_BRIGHTNESS, EffectsClip.GRADE_CONTRAST,
        EffectsClip.GRADE_SATURATION, EffectsClip.GRADE_VIBRANCE, EffectsClip.GRADE_HUE,
        EffectsClip.GRADE_INVERT, EffectsClip.GRADE_FILM, EffectsClip.GRADE_TEMPERATURE, EffectsClip.GRADE_TINT, EffectsClip.GRADE_LEVELS_BLACK,
        EffectsClip.GRADIENT_STRENGTH, EffectsClip.VIGNETTE_STRENGTH, EffectsClip.GRAIN_STRENGTH,
        EffectsClip.VINTAGE_STRENGTH, EffectsClip.VINTAGE_DUST, EffectsClip.LIGHT_LEAK_STRENGTH
    );

    private static final List<String> WHEEL_KEYS = List.of(
        EffectsClip.GRADE_LIFT, EffectsClip.GRADE_GAMMA, EffectsClip.GRADE_GAIN
    );

    private boolean isActive(Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if (values != null)
        {
            for (String id : ACTIVE_KEYS)
            {
                if (Math.abs(values.getOrDefault(id, 0D)) > 0.000001D)
                {
                    return true;
                }
            }

            if (Math.abs(values.getOrDefault(EffectsClip.GRADE_LEVELS_WHITE, 1D) - 1D) > 0.000001D
                || Math.abs(values.getOrDefault(EffectsClip.GRADE_LEVELS_GAMMA, 1D) - 1D) > 0.000001D)
            {
                return true;
            }
        }

        if (colorValues != null)
        {
            for (String id : WHEEL_KEYS)
            {
                if ((colorValues.getOrDefault(id, 0) & 0xFFFFFF) != 0)
                {
                    return true;
                }
            }
        }

        return false;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues, Supplier<Texture> screenCapture)
    {
        if (((values == null || values.isEmpty()) && (colorValues == null || colorValues.isEmpty()))
            || PostProcessPipelines.colorGradePipeline == null
            || !this.isActive(values, colorValues))
        {
            return false;
        }

        Map<String, Double> v = values == null ? Map.of() : values;
        RenderTarget fb = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);
        Texture screenTex = screenCapture.get();
        UniformBlock block = PostProcessPipelines.COLOR_GRADE;
        float time = v.getOrDefault("effects.time", 0D).floatValue();

        block.set("u_aspect", (float) fbW / (float) fbH);
        block.set("u_time", time);

        block.set("u_exposure", v.getOrDefault(EffectsClip.GRADE_EXPOSURE, 0D).floatValue());
        block.set("u_filmCurve",
            v.getOrDefault(EffectsClip.GRADE_FILM, 0D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_FILM_CURVE, 0D).floatValue());
        block.set("u_brightness", v.getOrDefault(EffectsClip.GRADE_BRIGHTNESS, 0D).floatValue());
        block.set("u_contrast", v.getOrDefault(EffectsClip.GRADE_CONTRAST, 0D).floatValue());
        block.set("u_saturation", v.getOrDefault(EffectsClip.GRADE_SATURATION, 0D).floatValue());
        block.set("u_vibrance", v.getOrDefault(EffectsClip.GRADE_VIBRANCE, 0D).floatValue());
        block.set("u_hue", v.getOrDefault(EffectsClip.GRADE_HUE, 0D).floatValue());
        block.set("u_invert", v.getOrDefault(EffectsClip.GRADE_INVERT, 0D).floatValue());

        block.set("u_whiteBalance",
            v.getOrDefault(EffectsClip.GRADE_TEMPERATURE, 0D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_TINT, 0D).floatValue());
        block.set("u_levels",
            v.getOrDefault(EffectsClip.GRADE_LEVELS_BLACK, 0D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_LEVELS_WHITE, 1D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_LEVELS_GAMMA, 1D).floatValue());

        PostProcessShaderHelper.setColorUniform(block, "u_lift", colorValues, EffectsClip.GRADE_LIFT, 0x00000000);
        PostProcessShaderHelper.setColorUniform(block, "u_gamma", colorValues, EffectsClip.GRADE_GAMMA, 0x00000000);
        PostProcessShaderHelper.setColorUniform(block, "u_gain", colorValues, EffectsClip.GRADE_GAIN, 0x00000000);

        block.set("u_gradientStrength", v.getOrDefault(EffectsClip.GRADIENT_STRENGTH, 0D).floatValue());
        PostProcessShaderHelper.setColorUniform(block, "u_gradientColorA", colorValues, EffectsClip.GRADIENT_COLOR_A, 0xFF1A4B8C);
        PostProcessShaderHelper.setColorUniform(block, "u_gradientColorB", colorValues, EffectsClip.GRADIENT_COLOR_B, 0xFFFF8A3D);
        block.set("u_gradientAngle", v.getOrDefault(EffectsClip.GRADIENT_ANGLE, 0D).floatValue());

        block.set("u_vignette",
            v.getOrDefault(EffectsClip.VIGNETTE_STRENGTH, 0D).floatValue(),
            v.getOrDefault(EffectsClip.VIGNETTE_SMOOTHNESS, 0.5D).floatValue());
        PostProcessShaderHelper.setColorUniform(block, "u_vigColor", colorValues, EffectsClip.VIGNETTE_COLOR, 0xFF000000);

        float grainSeed = (float) ((Math.sin(time * 123.45D + v.getOrDefault("effects.seed", 0D) * 17.31D) * 43758.5453D) % 1D);

        block.set("u_grain",
            v.getOrDefault(EffectsClip.GRAIN_STRENGTH, 0D).floatValue(),
            Math.max(1F, v.getOrDefault(EffectsClip.GRAIN_SIZE, 1D).floatValue()),
            grainSeed);

        block.set("u_filmFinish",
            v.getOrDefault(EffectsClip.VINTAGE_STRENGTH, 0D).floatValue(),
            v.getOrDefault(EffectsClip.VINTAGE_DUST, 0D).floatValue(),
            v.getOrDefault(EffectsClip.LIGHT_LEAK_STRENGTH, 0D).floatValue());

        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.colorGradePipeline, screenTex.id, 0, 0);

        return true;
    }

    public void delete()
    {}
}
