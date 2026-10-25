package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.TextureTransform;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Atlases;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;

import java.util.HashMap;
import java.util.Map;

/** Blended armor pipelines retain vanilla shaders while selecting their depth-write policy. */
public final class SoftArmorLayers
{
    private static final Map<Identifier, RenderLayer> BASE_NO_DEPTH = new HashMap<>();
    private static final Map<Identifier, RenderLayer> GLINT = new HashMap<>();
    private static final RenderPipeline BASE = variant(RenderPipelines.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL, "soft_armor", true);
    private static final RenderPipeline GLINT_PIPELINE = variant(RenderPipelines.GLINT, "soft_armor_iris_glint", true);
    private static RenderLayer trimNoDepth;
    private static RenderLayer irisGlint;

    private SoftArmorLayers()
    {}

    public static RenderLayer base(Identifier texture, boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderLayers.itemEntityTranslucentCull(texture);
        }

        return BASE_NO_DEPTH.computeIfAbsent(texture, (id) -> RenderLayer.of("bbs_soft_armor",
            RenderSetup.builder(BASE).texture("Sampler0", id).useLightmap().useOverlay().translucent().build()));
    }

    public static RenderLayer trim(boolean depthWrite)
    {
        if (depthWrite)
        {
            return RenderLayers.itemEntityTranslucentCull(Atlases.ARMOR_TRIMS);
        }

        if (trimNoDepth == null)
        {
            trimNoDepth = base(Atlases.ARMOR_TRIMS, false);
        }

        return trimNoDepth;
    }

    public static RenderLayer glint(Identifier armorTexture)
    {
        if (BBSRendering.isIrisShadersEnabled())
        {
            return irisGlint();
        }

        return GLINT.computeIfAbsent(armorTexture, (id) -> RenderLayer.of("bbs_soft_armor_glint",
            RenderSetup.builder(BBSShaders.getSoftArmorGlintPipeline())
                .texture("Sampler0", ItemRenderer.ENTITY_ENCHANTMENT_GLINT)
                .texture("Sampler1", id)
                .textureTransform(TextureTransform.ARMOR_ENTITY_GLINT_TEXTURING)
                .build()));
    }

    public static RenderLayer irisGlint()
    {
        if (irisGlint == null)
        {
            irisGlint = RenderLayer.of("bbs_soft_armor_iris_glint", RenderSetup.builder(GLINT_PIPELINE)
                .texture("Sampler0", ItemRenderer.ENTITY_ENCHANTMENT_GLINT)
                .textureTransform(TextureTransform.ARMOR_ENTITY_GLINT_TEXTURING)
                .build());
        }

        return irisGlint;
    }

    /** Copies the shader contract so Iris recognizes the same vanilla pass on the variant. */
    private static RenderPipeline variant(RenderPipeline source, String name, boolean cull)
    {
        RenderPipeline.Builder builder = PipelineVariants.copy(source, Identifier.of(BBSMod.MOD_ID, "pipeline/" + name))
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(false).withCull(cull);

        RenderPipeline pipeline = RenderPipelines.register(builder.build());

        if (BBSRendering.isIrisLoaded())
        {
            IrisFormPipelines.register(pipeline, source, false);
        }

        return pipeline;
    }
}
