package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.DepthConvention;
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
public class CinematicDepthShader
{
    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues, int sceneDepthTexId, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty() || PostProcessPipelines.cinematicDepthPipeline == null)
        {
            return false;
        }

        float dofStrength = values.getOrDefault(EffectsClip.DOF_STRENGTH, 0D).floatValue();
        float underwaterStrength = values.getOrDefault(EffectsClip.UNDERWATER_STRENGTH, 0D).floatValue();

        if (dofStrength <= 0.0001F && underwaterStrength <= 0.0001F)
        {
            return false;
        }

        RenderTarget fb = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);
        Texture screenTex = screenCapture.get();
        UniformBlock block = PostProcessPipelines.CINEMATIC_DEPTH;

        block.set("u_texelSize", 1F / fbW, 1F / fbH);
        block.set("u_aspect", (float) fbW / (float) fbH);
        block.set("u_time", values.getOrDefault("effects.time", 0D).floatValue());
        block.set("u_hasDepth", sceneDepthTexId > 0 ? 1F : 0F);
        block.set("u_depthFar", (float) DepthConvention.FARTHEST);

        block.set("u_dofStrength", dofStrength);
        block.set("u_dofFocusDistance", values.getOrDefault(EffectsClip.DOF_FOCUS_DISTANCE, 0.15D).floatValue());
        block.set("u_dofFocusRange", values.getOrDefault(EffectsClip.DOF_FOCUS_RANGE, 0.08D).floatValue());
        block.set("u_dofAutofocus", values.getOrDefault(EffectsClip.DOF_AUTOFOCUS, 0D).floatValue());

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
