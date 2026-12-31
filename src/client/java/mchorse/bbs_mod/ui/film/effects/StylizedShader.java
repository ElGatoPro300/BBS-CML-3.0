package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Dedicated post-processing pass for stylized effects:
 * Pixelate/Retro (with Bayer dither & quantization), Digital Glitch,
 * Anime Speedlines, CRT Monitor, and Comic Halftone.
 */
final class StylizedShader
{
    private final SceneProjection scene;

    StylizedShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues, int sceneDepthTexId, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty() || PostProcessPipelines.stylizedPipeline == null)
        {
            return false;
        }

        float pixelateStr = values.getOrDefault(EffectsClip.PIXELATE_STRENGTH, 0D).floatValue();
        float glitchStr = values.getOrDefault(EffectsClip.GLITCH_STRENGTH, 0D).floatValue();
        float speedlinesStr = values.getOrDefault(EffectsClip.SPEEDLINES_STRENGTH, 0D).floatValue();
        float crtStr = values.getOrDefault(EffectsClip.CRT_STRENGTH, 0D).floatValue();
        float halftoneStr = values.getOrDefault(EffectsClip.HALFTONE_STRENGTH, 0D).floatValue();

        if (pixelateStr <= 0.0001F && glitchStr <= 0.0001F && speedlinesStr <= 0.0001F
            && crtStr <= 0.0001F && halftoneStr <= 0.0001F)
        {
            return false;
        }

        RenderTarget fb = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);
        Texture screenTex = screenCapture.get();
        UniformBlock block = PostProcessPipelines.STYLIZED;

        block.set("u_hasDepth", sceneDepthTexId > 0 ? 1F : 0F);
        this.scene.setDepth(block);
        block.set("u_texelSize", 1F / fbW, 1F / fbH);
        block.set("u_aspect", (float) fbW / (float) fbH);
        block.set("u_time", values.getOrDefault("effects.time", 0D).floatValue());
        block.set("u_seed", values.getOrDefault("effects.seed", 0D).floatValue());

        block.set("u_pixelate",
            pixelateStr,
            values.getOrDefault(EffectsClip.PIXELATE_SIZE, 6D).floatValue() * PictureScale.get(values, "pixelate", fbH),
            values.getOrDefault(EffectsClip.PIXELATE_COLORS, 0D).floatValue(),
            values.getOrDefault(EffectsClip.PIXELATE_DITHER, 0D).floatValue());

        block.set("u_glitch",
            glitchStr,
            values.getOrDefault(EffectsClip.GLITCH_BLOCKS, 16D).floatValue(),
            values.getOrDefault(EffectsClip.GLITCH_SPEED, 8D).floatValue());

        block.set("u_speedlines",
            speedlinesStr,
            values.getOrDefault(EffectsClip.SPEEDLINES_DENSITY, 48D).floatValue(),
            values.getOrDefault(EffectsClip.SPEEDLINES_RADIUS, 0.45D).floatValue(),
            values.getOrDefault(EffectsClip.SPEEDLINES_SPEED, 10D).floatValue());
        PostProcessShaderHelper.setColorUniform(block, "u_speedlinesColor", colorValues, EffectsClip.SPEEDLINES_COLOR, 0xFFFFFFFF);

        block.set("u_crt",
            crtStr,
            values.getOrDefault(EffectsClip.CRT_CURVATURE, 0.35D).floatValue(),
            values.getOrDefault(EffectsClip.CRT_SCANLINES, 0.5D).floatValue(),
            Math.max(1, Math.round(PictureScale.get(values, "crt", fbH))));

        block.set("u_halftone",
            halftoneStr,
            values.getOrDefault(EffectsClip.HALFTONE_SCALE, 90D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_ANGLE, 45D).floatValue());

        block.set("u_halftoneDepth",
            values.getOrDefault(EffectsClip.HALFTONE_DEPTH, 0D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_FOCUS_DISTANCE, 0.15D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_FOCUS_RANGE, 0.08D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_AUTOFOCUS, 0D).floatValue());

        block.set("u_halftoneComic",
            values.getOrDefault(EffectsClip.HALFTONE_CMYK_SHIFT, 0.4D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_HATCHING, 0.35D).floatValue(),
            PictureScale.get(values, "halftone", fbH));

        int depthTex = sceneDepthTexId > 0 ? sceneDepthTexId : screenTex.id;

        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.stylizedPipeline, screenTex.id, depthTex, 0);

        return true;
    }

    public void delete()
    {}
}
