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
 * Dedicated post-processing shader pass for anime/manga impact frames.
 */
final class ImpactFrameShader
{
    private final SceneProjection scene;

    ImpactFrameShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues, int depthTexId, int terrainDepthTexId, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty() || PostProcessPipelines.impactFramePipeline == null)
        {
            return false;
        }

        float strength = values.getOrDefault(EffectsClip.IMPACT_STRENGTH, 0D).floatValue();

        if (strength <= 0.0001F)
        {
            return false;
        }

        RenderTarget fb = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);
        float edgeStrength = values.getOrDefault(EffectsClip.IMPACT_EDGE_STRENGTH, 0.8D).floatValue();
        float depthSplit = values.getOrDefault(EffectsClip.IMPACT_DEPTH_SPLIT, 0D).floatValue();
        int resolvedTerrainDepthId = terrainDepthTexId > 0 ? terrainDepthTexId : depthTexId;
        Texture screenTex = screenCapture.get();
        UniformBlock block = PostProcessPipelines.IMPACT_FRAME;

        block.set("u_texelSize", 1F / fbW, 1F / fbH);
        block.set("u_aspect", (float) fbW / (float) fbH);
        block.set("u_hasDepth", depthTexId > 0 ? 1F : 0F);
        block.set("u_depthFar", (float) DepthConvention.FARTHEST);
        this.scene.setDepth(block);

        float time = values.getOrDefault("effects.time", 0D).floatValue();
        float seedVal = values.getOrDefault("effects.seed", 0D).floatValue();

        block.set("u_seed", seedVal + (float) Math.floor(time * 20F) * 0.173F);
        block.set("u_strength", strength);
        block.set("u_threshold", values.getOrDefault(EffectsClip.IMPACT_THRESHOLD, 0.5D).floatValue());
        block.set("u_contrast", values.getOrDefault(EffectsClip.IMPACT_CONTRAST, 0.95D).floatValue());
        block.set("u_edgeStrength", edgeStrength);
        block.set("u_edgeThickness", values.getOrDefault(EffectsClip.IMPACT_EDGE_THICKNESS, 1.5D).floatValue() * PictureScale.get(values, "impact", fbH));
        block.set("u_center",
            values.getOrDefault(EffectsClip.IMPACT_CENTER_X, 0.5D).floatValue(),
            values.getOrDefault(EffectsClip.IMPACT_CENTER_Y, 0.5D).floatValue());

        block.set("u_blastRadius", values.getOrDefault(EffectsClip.IMPACT_BLAST_RADIUS, 0.35D).floatValue());
        block.set("u_raysStrength", values.getOrDefault(EffectsClip.IMPACT_RAYS_STRENGTH, 0.8D).floatValue());
        block.set("u_raysDensity", values.getOrDefault(EffectsClip.IMPACT_RAYS_DENSITY, 45D).floatValue());
        block.set("u_smearStrength", values.getOrDefault(EffectsClip.IMPACT_SMEAR_STRENGTH, 0D).floatValue());
        block.set("u_lightningStrength", values.getOrDefault(EffectsClip.IMPACT_LIGHTNING_STRENGTH, 0D).floatValue());
        block.set("u_slashStrength", values.getOrDefault(EffectsClip.IMPACT_SLASH_STRENGTH, 0D).floatValue());
        block.set("u_slashAngle", values.getOrDefault(EffectsClip.IMPACT_SLASH_ANGLE, -15D).floatValue());
        block.set("u_slashWidth", values.getOrDefault(EffectsClip.IMPACT_SLASH_WIDTH, 0.08D).floatValue());
        block.set("u_depthSplit", depthSplit);
        block.set("u_depthCutoff", values.getOrDefault(EffectsClip.IMPACT_DEPTH_CUTOFF, 0.2D).floatValue());
        block.set("u_coreGlow", values.getOrDefault(EffectsClip.IMPACT_CORE_GLOW, 0D).floatValue());
        block.set("u_invert", values.getOrDefault(EffectsClip.IMPACT_INVERT, 0D).floatValue());

        PostProcessShaderHelper.setColorUniform(block, "u_darkColor", colorValues, EffectsClip.IMPACT_DARK_COLOR, 0xFF000000);
        PostProcessShaderHelper.setColorUniform(block, "u_lightColor", colorValues, EffectsClip.IMPACT_LIGHT_COLOR, 0xFFFFFFFF);
        PostProcessShaderHelper.setColorUniform(block, "u_coreColor", colorValues, EffectsClip.IMPACT_CORE_COLOR, 0xFFFFF4CC);

        int depthTex = depthTexId > 0 ? depthTexId : screenTex.id;
        int terrainTex = resolvedTerrainDepthId > 0 ? resolvedTerrainDepthId : screenTex.id;

        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.impactFramePipeline, screenTex.id, depthTex, terrainTex);

        return true;
    }

    public void delete()
    {}
}
