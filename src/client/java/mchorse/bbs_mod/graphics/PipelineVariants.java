package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Cached pipeline policies for scoped form draws; shader contracts and Iris mappings remain intact. Each variant has a
 * program of its own: the uniforms are in blocks that all the programs read, so they need not share one.
 */
public final class PipelineVariants
{
    private static final String SCOPED_PATH = "pipeline/scoped_";
    private static final Map<Key, RenderPipeline> CACHE = new HashMap<>();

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
            DepthStencilState depth = source.getDepthStencilState();
            DepthStencilState scopedDepth = depth == null && !depthWrite && depthTest == null ? null
                : new DepthStencilState(depthTest == null ? depth == null ? CompareOp.ALWAYS_PASS : depth.depthTest()
                    : depthTest ? DepthConvention.CLOSER_OR_EQUAL_OP : CompareOp.ALWAYS_PASS, depthWrite,
                    depth == null ? 0F : depth.depthBiasScaleFactor(), depth == null ? 0F : depth.depthBiasConstant());
            ColorTargetState color = contract.getColorTargetStates().get(0);
            RenderPipeline.Builder builder = copy(contract, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, SCOPED_PATH + CACHE.size()))
                .withVertexBinding(0, source.getVertexFormatBinding(0)).withPrimitiveTopology(source.getPrimitiveTopology())
                .withDepthStencilState(Optional.ofNullable(scopedDepth))
                .withCull(source.isCull())
                .withColorTargetState(new ColorTargetState(blend
                    ? Optional.of(source.getColorTargetStates().get(0).blendFunction().orElse(BlendFunction.TRANSLUCENT))
                    : color.blendFunction(), color.format(), colorWrite ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE));

            RenderPipeline pipeline = RenderPipelines.register(builder.build());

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
            && !BBSMod.MOD_ID.equals(pipeline.getShaders().get(ShaderType.FRAGMENT).getNamespace())
            && !BBSModClient.getSoftTransparency().getPostComposite().isFlushing();
    }

    public static RenderPipeline.Builder copy(RenderPipeline source, Identifier location)
    {
        RenderPipeline.Builder builder = RenderPipelineUtils.withUniforms(source).withLocation(location)
            .withVertexShader(source.getShaders().get(ShaderType.VERTEX)).withFragmentShader(source.getShaders().get(ShaderType.FRAGMENT))
            .withVertexBinding(0, source.getVertexFormatBinding(0)).withPrimitiveTopology(source.getPrimitiveTopology())
            .withDepthStencilState(Optional.ofNullable(source.getDepthStencilState()))
            .withColorTargetState(source.getColorTargetStates().get(0)).withCull(source.isCull())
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
