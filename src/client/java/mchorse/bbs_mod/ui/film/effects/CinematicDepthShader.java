package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Dedicated post-processing pass for depth-aware cinematic optical effects:
 * Depth of Field (DoF) and Underwater refraction/caustics/fog.
 */
final class CinematicDepthShader
{
    private final SceneProjection scene;

    CinematicDepthShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues, int sceneDepthTexId, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty() || PostProcessPipelines.cinematicDepthPipeline == null)
        {
            return false;
        }

        float underwaterStrength = values.getOrDefault(EffectsClip.UNDERWATER_STRENGTH, 0D).floatValue();

        if (underwaterStrength <= 0.0001F)
        {
            return false;
        }

        RenderTarget fb = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);
        Texture screenTex = screenCapture.get();
        UniformBlock block = PostProcessPipelines.CINEMATIC_DEPTH;

        float scale = PictureScale.get(values, "underwater", fbH);

        block.set("u_texelSize", scale / fbW, scale / fbH);
        block.set("u_aspect", (float) fbW / (float) fbH);
        block.set("u_time", values.getOrDefault("effects.time", 0D).floatValue());
        block.set("u_hasDepth", sceneDepthTexId > 0 ? 1F : 0F);
        this.scene.setDepth(block);

        block.set("u_underwaterStrength", underwaterStrength);
        block.set("u_underwaterDistortion", values.getOrDefault(EffectsClip.UNDERWATER_DISTORTION, 0.5D).floatValue());
        block.set("u_underwaterCaustics", values.getOrDefault(EffectsClip.UNDERWATER_CAUSTICS, 0.6D).floatValue());
        block.set("u_underwaterFog", values.getOrDefault(EffectsClip.UNDERWATER_FOG, 0.5D).floatValue());
        PostProcessShaderHelper.setColorUniform(block, "u_underwaterColor", colorValues, EffectsClip.UNDERWATER_COLOR, 0xFF0A4D68);

        int depthTex = sceneDepthTexId > 0 ? sceneDepthTexId : screenTex.id;

        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.cinematicDepthPipeline, screenTex.id, depthTex, 0);

        return true;
    }

    public void delete()
    {}
}
