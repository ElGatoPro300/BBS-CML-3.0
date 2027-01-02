package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.SurfaceBlend;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/** Cached pipeline policies for scoped form draws; shader contracts and Iris mappings remain intact. */
public final class PipelineVariants
{
    private static final String SCOPED_PATH = "pipeline/scoped_";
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
            case ADD -> new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE);
            case DARKEN -> new BlendFunction(BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_ALPHA);
            case COVER -> new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA);
            case HALO, HALO_DEPTH -> new BlendFunction(BlendFactor.ONE, BlendFactor.ONE);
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
            DepthStencilState depth = source.getDepthStencilState();
            DepthStencilState scopedDepth = depth == null && !depthWrite && depthTest == null ? null
                : new DepthStencilState(depthTest == null ? depth == null ? CompareOp.ALWAYS_PASS : depth.depthTest()
                    : depthTest ? DepthConvention.CLOSER_OR_EQUAL_OP : CompareOp.ALWAYS_PASS, depthWrite,
                    depth == null ? 0F : depth.depthBiasScaleFactor(), depth == null ? 0F : depth.depthBiasConstant());
            ColorTargetState color = contract.getColorTargetState();
            RenderPipeline.Builder builder = copy(contract, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, SCOPED_PATH + CACHE.size()))
                .withVertexBinding(0, formatOf(source)).withPrimitiveTopology(source.getPrimitiveTopology())
                .withDepthStencilState(Optional.ofNullable(scopedDepth))
                .withCull(source.isCull())
                .withColorTargetState(new ColorTargetState(blend
                    ? Optional.of(surface == null ? source.getColorTargetState().blendFunction().orElse(BlendFunction.TRANSLUCENT) : blendOf(surface))
                    : color.blendFunction(), color.format(), colorWrite ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE));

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

    /**
     * Whether the pipeline is a scoped variant that kept the program of a vanilla layer (a translucent block): a shader
     * pack has to draw it like that layer, unless the pack already composed the frame and there is nothing left to follow.
     */
    public static boolean followsShaderPack(RenderPipeline pipeline)
    {
        return pipeline.getLocation().getPath().startsWith(SCOPED_PATH)
            && !BBSMod.MOD_ID.equals(pipeline.getFragmentShader().getNamespace())
            && !BBSModClient.getSoftTransparency().getPostComposite().isFlushing();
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
        RenderPipeline.Builder builder = RenderPipelineUtils.withUniforms(source).withLocation(location)
            .withVertexShader(source.getVertexShader()).withFragmentShader(source.getFragmentShader())
            .withVertexBinding(0, formatOf(source)).withPrimitiveTopology(source.getPrimitiveTopology())
            .withDepthStencilState(Optional.ofNullable(source.getDepthStencilState()))
            .withColorTargetState(source.getColorTargetState()).withCull(source.isCull())
            .withPolygonMode(source.getPolygonMode());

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

        return builder;
    }
}
