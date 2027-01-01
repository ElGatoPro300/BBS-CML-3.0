package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Cached pipeline policies for scoped form draws; shader contracts and Iris mappings remain intact. */
public final class PipelineVariants
{
    private static final Map<Key, RenderPipeline> CACHE = new HashMap<>();
    /** The pipeline each variant takes its program from. */
    private static final Map<RenderPipeline, RenderPipeline> CONTRACTS = new IdentityHashMap<>();

    private record Key(RenderPipeline source, RenderPipeline program, boolean depthWrite, boolean colorWrite, boolean blend, Boolean depthTest)
    {}

    private PipelineVariants()
    {}

    public static RenderPipeline get(RenderPipeline source, boolean depthWrite, boolean colorWrite, boolean blend)
    {
        return get(source, null, depthWrite, colorWrite, blend, null);
    }

    public static RenderPipeline get(RenderPipeline source, RenderPipeline program, boolean depthWrite, boolean colorWrite, boolean blend, Boolean depthTest)
    {
        Key key = new Key(source, program, depthWrite, colorWrite, blend, depthTest);

        return CACHE.computeIfAbsent(key, (entry) ->
        {
            RenderPipeline contract = program == null ? source : program;
            RenderPipeline.Builder builder = copy(contract, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/scoped_" + CACHE.size()))
                .withVertexFormat(source.getVertexFormat(), source.getVertexFormatMode())
                .withDepthTestFunction(depthTest == null ? source.getDepthTestFunction()
                    : depthTest ? DepthTestFunction.LEQUAL_DEPTH_TEST : DepthTestFunction.NO_DEPTH_TEST)
                .withCull(source.isCull()).withDepthWrite(depthWrite).withColorWrite(colorWrite);

            if (blend)
            {
                builder.withBlend(source.getBlendFunction().orElse(BlendFunction.TRANSLUCENT));
            }

            RenderPipeline pipeline = RenderPipelines.register(builder.build());

            /* The attributes of a program are the ones of a vertex format: only with the same one it can be shared */
            if (contract.getVertexFormat() == source.getVertexFormat())
            {
                CONTRACTS.put(pipeline, contractOf(contract));
            }

            if (BBSRendering.isIrisLoaded())
            {
                IrisFormPipelines.register(pipeline, contract, depthWrite);
            }

            return pipeline;
        });
    }

    /** @return the pipeline whose program a pipeline runs: itself, unless it is a variant of another */
    public static RenderPipeline contractOf(RenderPipeline pipeline)
    {
        return CONTRACTS.getOrDefault(pipeline, pipeline);
    }

    public static RenderPipeline.Builder copy(RenderPipeline source, Identifier location)
    {
        RenderPipeline.Builder builder = RenderPipeline.builder().withLocation(location)
            .withVertexShader(source.getVertexShader()).withFragmentShader(source.getFragmentShader())
            .withVertexFormat(source.getVertexFormat(), source.getVertexFormatMode())
            .withDepthTestFunction(source.getDepthTestFunction()).withDepthWrite(source.isWriteDepth())
            .withColorWrite(source.isWriteColor(), source.isWriteAlpha()).withCull(source.isCull())
            .withPolygonMode(source.getPolygonMode()).withColorLogic(source.getColorLogic())
            .withDepthBias(source.getDepthBiasScaleFactor(), source.getDepthBiasConstant());

        source.getBlendFunction().ifPresent(builder::withBlend);
        source.getSamplers().forEach(builder::withSampler);
        source.getShaderDefines().flags().forEach(builder::withShaderDefine);
        source.getShaderDefines().values().forEach((key, value) ->
        {
            try
            {
                builder.withShaderDefine(key, Integer.parseInt(value));
            }
            catch (NumberFormatException ignored)
            {
                builder.withShaderDefine(key, Float.parseFloat(value));
            }
        });

        for (RenderPipeline.UniformDescription uniform : source.getUniforms())
        {
            if (uniform.textureFormat() == null)
            {
                builder.withUniform(uniform.name(), uniform.type());
            }
            else
            {
                builder.withUniform(uniform.name(), uniform.type(), uniform.textureFormat());
            }
        }

        return builder;
    }
}
