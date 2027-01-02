package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.SurfaceBlend;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Cached pipeline policies for scoped form draws; shader contracts and Iris mappings remain intact. */
public final class PipelineVariants
{
    private static final Map<Key, RenderPipeline> CACHE = new HashMap<>();
    /** The pipeline each variant takes its program from. */
    private static final Map<RenderPipeline, RenderPipeline> CONTRACTS = new IdentityHashMap<>();

    private record Key(RenderPipeline source, RenderPipeline program, boolean depthWrite, boolean colorWrite, boolean blend, Boolean depthTest, SurfaceBlend surface)
    {}

    private PipelineVariants()
    {}

    private static BlendFunction blendOf(SurfaceBlend blend)
    {
        return switch (blend)
        {
            case ADD -> new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE);
            case DARKEN -> new BlendFunction(SourceFactor.ZERO, DestFactor.ONE_MINUS_SRC_ALPHA);
            case COVER -> new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA);
            case HALO, HALO_DEPTH -> new BlendFunction(SourceFactor.ONE, DestFactor.ONE);
        };
    }

    public static RenderPipeline get(RenderPipeline source, boolean depthWrite, boolean colorWrite, boolean blend)
    {
        return get(source, null, depthWrite, colorWrite, blend, null, null);
    }

    public static RenderPipeline get(RenderPipeline source, RenderPipeline program, boolean depthWrite, boolean colorWrite, boolean blend, Boolean depthTest, SurfaceBlend surface)
    {
        Key key = new Key(source, program, depthWrite, colorWrite, blend, depthTest, surface);

        return CACHE.computeIfAbsent(key, (entry) ->
        {
            RenderPipeline contract = program == null ? source : program;
            RenderPipeline.Builder builder = copy(contract, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/scoped_" + CACHE.size()))
                .withVertexFormat(formatOf(source), source.getVertexFormatMode())
                .withDepthTestFunction(depthTest == null ? source.getDepthTestFunction()
                    : depthTest ? DepthTestFunction.LEQUAL_DEPTH_TEST : DepthTestFunction.NO_DEPTH_TEST)
                .withCull(source.isCull()).withDepthWrite(depthWrite).withColorWrite(colorWrite);

            if (blend)
            {
                builder.withBlend(surface == null ? source.getBlendFunction().orElse(BlendFunction.TRANSLUCENT) : blendOf(surface));
            }

            RenderPipeline pipeline = RenderPipelines.register(builder.build());

            /* The attributes of a program are the ones of a vertex format: only with the same one it can be shared */
            if (formatOf(contract) == formatOf(source))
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

    /** @return the format of the vertices of a pipeline, the same with a shader pack and without it: a variant that is made with one is used without it too */
    public static VertexFormat formatOf(RenderPipeline pipeline)
    {
        return BBSRendering.isIrisLoaded() ? IrisFormPipelines.formatOf(pipeline) : pipeline.getVertexFormat();
    }

    public static RenderPipeline.Builder copy(RenderPipeline source, Identifier location)
    {
        RenderPipeline.Builder builder = RenderPipeline.builder().withLocation(location)
            .withVertexShader(source.getVertexShader()).withFragmentShader(source.getFragmentShader())
            .withVertexFormat(formatOf(source), source.getVertexFormatMode())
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
