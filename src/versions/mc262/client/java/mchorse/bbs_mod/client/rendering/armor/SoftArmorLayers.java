package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.HashMap;
import java.util.Map;

/** Blended armor pipelines retain vanilla shaders while selecting their depth-write policy. */
public final class SoftArmorLayers
{
    private static final Map<Identifier, RenderType> BASE_NO_DEPTH = new HashMap<>();
    private static final Map<Identifier, RenderType> GLINT = new HashMap<>();
    private static final RenderPipeline BASE = variant(RenderPipelines.ENTITY_TRANSLUCENT_CULL, "soft_armor", true);
    private static final RenderPipeline GLINT_PIPELINE = variant(RenderPipelines.GLINT, "soft_armor_iris_glint", true);
    private static RenderType trimNoDepth;
    private static RenderType irisGlint;

    private SoftArmorLayers()
    {}

    public static RenderType base(Identifier texture, boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderTypes.entityTranslucentCullItemTarget(texture);
        }

        return BASE_NO_DEPTH.computeIfAbsent(texture, (id) -> RenderType.create("bbs_soft_armor",
            RenderSetup.builder(BASE).withTexture("Sampler0", id).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
    }

    public static RenderType trim(boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderTypes.entityTranslucentCullItemTarget(AtlasIds.ARMOR_TRIMS);
        }

        if (trimNoDepth == null)
        {
            trimNoDepth = base(AtlasIds.ARMOR_TRIMS, false);
        }

        return trimNoDepth;
    }

    public static RenderType glint(Identifier armorTexture)
    {
        if (BBSRendering.isIrisShadersEnabled())
        {
            return irisGlint();
        }

        return GLINT.computeIfAbsent(armorTexture, (id) -> RenderType.create("bbs_soft_armor_glint",
            RenderSetup.builder(BBSShaders.getSoftArmorGlintPipeline())
                .withTexture("Sampler0", ItemFeatureRenderer.ENCHANTED_GLINT_ARMOR)
                .withTexture("Sampler1", id)
                .setTextureTransform(TextureTransform.ARMOR_ENTITY_GLINT_TEXTURING)
                .createRenderSetup()));
    }

    public static RenderType irisGlint()
    {
        if (irisGlint == null)
        {
            irisGlint = RenderType.create("bbs_soft_armor_iris_glint", RenderSetup.builder(GLINT_PIPELINE)
                .withTexture("Sampler0", ItemFeatureRenderer.ENCHANTED_GLINT_ARMOR)
                .setTextureTransform(TextureTransform.ARMOR_ENTITY_GLINT_TEXTURING)
                .createRenderSetup());
        }

        return irisGlint;
    }

    /** Copies the shader contract so Iris recognizes the same vanilla pass on the variant. */
    private static RenderPipeline variant(RenderPipeline source, String name, boolean cull)
    {
        RenderPipeline.Builder builder = PipelineVariants.copy(source, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/" + name))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, false)).withCull(cull);

        RenderPipeline pipeline = RenderPipelines.register(builder.build());

        if (BBSRendering.isIrisLoaded())
        {
            IrisFormPipelines.register(pipeline, source, false);
        }

        return pipeline;
    }
}
