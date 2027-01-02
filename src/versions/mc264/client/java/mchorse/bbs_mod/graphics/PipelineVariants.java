package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.client.rendering.holes.HoleSources;
import mchorse.bbs_mod.effects.color.render.SurfaceBlend;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cached pipeline policies for scoped form draws; shader contracts and Iris mappings remain intact. Each variant has a
 * program of its own: the uniforms are in blocks that all the programs read, so they need not share one.
 */
public final class PipelineVariants
{
    private static final Map<Key, RenderPipeline> CACHE = new HashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> DOUBLE_SIDED = new HashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> TRIANGLES = new HashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> COLOR_ONLY = new HashMap<>();
    private static final Map<BlendKey, RenderPipeline> BLEND = new HashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> NO_BLEND = new HashMap<>();
    private static final Map<DepthStencilKey, RenderPipeline> DEPTH_STENCIL = new HashMap<>();
    private static final Map<ColorTargetsKey, RenderPipeline> COLOR_TARGETS = new HashMap<>();

    private static final Map<RenderPipeline, RenderPipeline> HOLED = new HashMap<>();
    private static final BindGroupLayout HOLE_PICTURE = BindGroupLayout.builder().withUniform(HoleSourcePatch.SAMPLER, UniformType.COMBINED_IMAGE_SAMPLER).build();

    private record Key(RenderPipeline source, RenderPipeline program, boolean depthWrite, boolean colorWrite, boolean blend, Boolean depthTest, SurfaceBlend surface)
    {}

    private record BlendKey(RenderPipeline source, BlendFunction blend)
    {}

    private record DepthStencilKey(RenderPipeline source, CompareOp depthTest, boolean writeDepth, float biasScale, float biasConstant)
    {}

    private record ColorTargetsKey(RenderPipeline source, List<ColorTargetState> targets)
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

    public static RenderPipeline asTriangles(RenderPipeline source)
    {
        if (source == null || source.getPrimitiveTopology() == VertexFormat.Mode.TRIANGLES)
        {
            return source;
        }

        return TRIANGLES.computeIfAbsent(source, (src) ->
        {
            RenderPipeline pipeline = BbsRenderPipelines.register(
                copy(src, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/triangles_" + TRIANGLES.size()))
                    .withPrimitiveTopology(VertexFormat.Mode.TRIANGLES)
                    .build()
            );

            if (BBSRendering.isIrisLoaded())
            {
                boolean depthWrite = src.getDepthStencilState() != null && src.getDepthStencilState().writeDepth();

                IrisFormPipelines.register(pipeline, src, depthWrite);
            }

            return pipeline;
        });
    }

    public static RenderPipeline withBlend(RenderPipeline source, BlendFunction blend)
    {
        if (source == null || blend == null)
        {
            return source;
        }

        return BLEND.computeIfAbsent(new BlendKey(source, blend), (key) ->
        {
            ColorTargetState primary = primaryColorTarget(key.source());
            RenderPipeline pipeline = BbsRenderPipelines.register(
                copy(key.source(), Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/blend_" + BLEND.size()))
                    .withColorTargetState(new ColorTargetState(Optional.of(key.blend()), primary.writeMask()))
                    .build()
            );

            if (BBSRendering.isIrisLoaded())
            {
                boolean depthWrite = key.source().getDepthStencilState() != null && key.source().getDepthStencilState().writeDepth();

                IrisFormPipelines.register(pipeline, key.source(), depthWrite);
            }

            return pipeline;
        });
    }

    public static RenderPipeline withoutBlend(RenderPipeline source)
    {
        if (source == null || primaryColorTarget(source).blendFunction().isEmpty())
        {
            return source;
        }

        return NO_BLEND.computeIfAbsent(source, (src) ->
        {
            ColorTargetState primary = primaryColorTarget(src);
            RenderPipeline pipeline = BbsRenderPipelines.register(
                copy(src, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/no_blend_" + NO_BLEND.size()))
                    .withColorTargetState(new ColorTargetState(Optional.empty(), primary.writeMask()))
                    .build()
            );

            if (BBSRendering.isIrisLoaded())
            {
                boolean depthWrite = src.getDepthStencilState() != null && src.getDepthStencilState().writeDepth();

                IrisFormPipelines.register(pipeline, src, depthWrite);
            }

            return pipeline;
        });
    }

    public static RenderPipeline withDepthStencil(RenderPipeline source, CompareOp depthTest, boolean writeDepth, float biasScale, float biasConstant)
    {
        if (source == null || depthTest == null)
        {
            return source;
        }

        DepthStencilState existing = source.getDepthStencilState();

        if (existing != null
            && existing.depthTest() == depthTest
            && existing.writeDepth() == writeDepth
            && Float.compare(existing.depthBiasScaleFactor(), biasScale) == 0
            && Float.compare(existing.depthBiasConstant(), biasConstant) == 0)
        {
            return source;
        }

        DepthStencilKey key = new DepthStencilKey(source, depthTest, writeDepth, biasScale, biasConstant);

        return DEPTH_STENCIL.computeIfAbsent(key, (entry) ->
        {
            DepthStencilState state = existing != null && existing.stencilTest() != null
                ? new DepthStencilState(entry.depthTest(), entry.writeDepth(), entry.biasScale(), entry.biasConstant(), existing.stencilTest())
                : new DepthStencilState(entry.depthTest(), entry.writeDepth(), entry.biasScale(), entry.biasConstant());
            RenderPipeline pipeline = BbsRenderPipelines.register(
                copy(entry.source(), Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/depth_" + DEPTH_STENCIL.size()))
                    .withDepthStencilState(state)
                    .build()
            );

            if (BBSRendering.isIrisLoaded())
            {
                IrisFormPipelines.register(pipeline, entry.source(), entry.writeDepth());
            }

            return pipeline;
        });
    }

    public static RenderPipeline withColorTargets(RenderPipeline source, List<ColorTargetState> targets)
    {
        if (source == null || targets == null || targets.isEmpty() || source.getColorTargetStates().equals(targets))
        {
            return source;
        }

        ColorTargetsKey key = new ColorTargetsKey(source, List.copyOf(targets));

        return COLOR_TARGETS.computeIfAbsent(key, (entry) ->
        {
            RenderPipeline.Builder builder = copy(entry.source(), Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/mrt_" + COLOR_TARGETS.size()));

            for (int i = 0; i < entry.targets().size(); i++)
            {
                builder.withColorTargetState(i, entry.targets().get(i));
            }

            RenderPipeline pipeline = BbsRenderPipelines.register(builder.build());

            if (BBSRendering.isIrisLoaded())
            {
                boolean depthWrite = entry.source().getDepthStencilState() != null && entry.source().getDepthStencilState().writeDepth();

                IrisFormPipelines.register(pipeline, entry.source(), depthWrite);
            }

            return pipeline;
        });
    }

    public static RenderPipeline colorOnly(RenderPipeline source)
    {
        if (source == null || source.getDepthStencilState() == null)
        {
            return source;
        }

        return COLOR_ONLY.computeIfAbsent(source, (src) ->
        {
            RenderPipeline pipeline = BbsRenderPipelines.register(
                copy(src, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/color_only_" + COLOR_ONLY.size()))
                    .withDepthStencilState(Optional.empty())
                    .build()
            );

            if (BBSRendering.isIrisLoaded())
            {
                IrisFormPipelines.register(pipeline, src, false);
            }

            return pipeline;
        });
    }

    /** @return the same with a program that leaves out the holes of a dissolve ({@link HoleSources}), or {@code null} when it does not take them */
    public static RenderPipeline withHoles(RenderPipeline source)
    {
        return HOLED.computeIfAbsent(source, (src) ->
        {
            String slot = HoleSources.ownSlotOf(src);

            if (slot == null || HoleSources.isBroken(src))
            {
                return null;
            }

            RenderPipeline pipeline = BbsRenderPipelines.register(
                copy(src, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/holes_" + HOLED.size()))
                    .withVertexShader(HoleSources.holed(src.getShaders().get(ShaderType.VERTEX), slot))
                    .withFragmentShader(HoleSources.holed(src.getShaders().get(ShaderType.FRAGMENT), slot))
                    .withBindGroupLayout(BBSUniforms.HOLES.getLayout())
                    .withBindGroupLayout(HOLE_PICTURE)
                    .build()
            );

            if (BBSRendering.isIrisLoaded())
            {
                IrisFormPipelines.register(pipeline, src, src.getDepthStencilState() != null && src.getDepthStencilState().writeDepth());
            }

            return pipeline;
        });
    }

    public static RenderPipeline doubleSided(RenderPipeline source)
    {
        if (source == null || !source.isCull())
        {
            return source;
        }

        return DOUBLE_SIDED.computeIfAbsent(source, (src) ->
        {
            RenderPipeline pipeline = BbsRenderPipelines.register(
                copy(src, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/double_sided_" + DOUBLE_SIDED.size()))
                    .withCull(false)
                    .build()
            );

            if (BBSRendering.isIrisLoaded())
            {
                boolean depthWrite = src.getDepthStencilState() != null && src.getDepthStencilState().writeDepth();

                IrisFormPipelines.register(pipeline, src, depthWrite);
            }

            return pipeline;
        });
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
                    : depthTest ? DepthConvention.CLOSER_OR_EQUAL : CompareOp.ALWAYS_PASS, depthWrite,
                    depth == null ? 0F : depth.depthBiasScaleFactor(), depth == null ? 0F : depth.depthBiasConstant());
            ColorTargetState color = primaryColorTarget(contract);
            VertexFormat sourceFormat = BBSRendering.isIrisLoaded()
                ? IrisUtils.withoutVertexExtension(() -> source.getVertexFormat())
                : source.getVertexFormat();
            RenderPipeline.Builder builder = copy(contract, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/scoped_" + CACHE.size()))
                .withVertexBinding(0, sourceFormat).withPrimitiveTopology(source.getPrimitiveTopology())
                .withDepthStencilState(Optional.ofNullable(scopedDepth))
                .withCull(source.isCull())
                .withColorTargetState(new ColorTargetState(blend
                    ? Optional.of(surface == null ? primaryColorTarget(source).blendFunction().orElse(BlendFunction.TRANSLUCENT) : blendOf(surface))
                    : color.blendFunction(), colorWrite ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE));

            RenderPipeline pipeline = BbsRenderPipelines.register(builder.build());

            if (BBSRendering.isIrisLoaded())
            {
                IrisFormPipelines.register(pipeline, contract, depthWrite);
            }

            return pipeline;
        });
    }

    public static RenderPipeline.Builder copy(RenderPipeline source, Identifier location)
    {
        VertexFormat baseFormat = BBSRendering.isIrisLoaded()
            ? IrisUtils.withoutVertexExtension(() -> source.getVertexFormat())
            : source.getVertexFormat();

        RenderPipeline.Builder builder = RenderPipelineUtils.withUniforms(source).withLocation(location)
            .withVertexShader(source.getShaders().get(ShaderType.VERTEX)).withFragmentShader(source.getShaders().get(ShaderType.FRAGMENT))
            .withVertexBinding(0, baseFormat).withPrimitiveTopology(source.getPrimitiveTopology())
            .withDepthStencilState(Optional.ofNullable(source.getDepthStencilState()))
            .withCull(source.isCull())
            .withPolygonMode(source.getPolygonMode());

        List<ColorTargetState> colorTargets = source.getColorTargetStates();

        if (colorTargets.isEmpty())
        {
            builder.withColorTargetState(ColorTargetState.DEFAULT);
        }
        else
        {
            for (int i = 0; i < colorTargets.size(); i++)
            {
                builder.withColorTargetState(i, colorTargets.get(i));
            }
        }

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

    private static ColorTargetState primaryColorTarget(RenderPipeline pipeline)
    {
        return pipeline.getColorTargetStates().isEmpty() ? ColorTargetState.DEFAULT : pipeline.getColorTargetStates().get(0);
    }
}
