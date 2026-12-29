package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.client.rendering.holes.HoleSources;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisCustomPass;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.texture.TextureHandle;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.util.ScissorState;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Backend-agnostic RenderPearl {@link RenderPass} executor shared by {@link ImmediateDraw},
 * {@link FullscreenPass}, and retained model VAOs.
 */
public final class RenderPearlDraw
{
    private static final Map<LayoutKey, RenderPassLayout> CUSTOM_LAYOUTS = new ConcurrentHashMap<>();
    private static Texture whitePixel;

    private RenderPearlDraw()
    {}

    public static void draw(MeshData buffer, RenderPipeline pipeline, List<PreparedRenderType.Texture> layerTextures, Matrix4f modelView, Matrix4f textureMatrix)
    {
        draw(buffer, pipeline, layerTextures, modelView, textureMatrix, false);
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, List<PreparedRenderType.Texture> layerTextures, Matrix4f modelView, Matrix4f textureMatrix, boolean preserveBlend)
    {
        try (buffer)
        {
            if (pipeline == null)
            {
                return;
            }

            MeshData.DrawState state = buffer.drawState();

            if (state.vertexCount() <= 0)
            {
                return;
            }

            GpuDevice device = RenderSystem.tryGetDevice();

            if (device == null)
            {
                return;
            }

            ByteBuffer vertexBytes = buffer.vertexBuffer();

            if (vertexBytes == null || vertexBytes.remaining() == 0)
            {
                return;
            }

            ByteBuffer indexBytes = buffer.indexBuffer();
            PrimitiveTopology topology = state.primitiveTopology();
            boolean hasCustomIndices = indexBytes != null && indexBytes.remaining() > 0;

            /* Front-face culling turns the triangles: the indices of the mesh are its own (it is released after this draw) */
            if (hasCustomIndices && turnsWinding(pipeline, topology))
            {
                FrontFaceWinding.reverse(indexBytes, state.indexType());
            }

            GpuBufferSlice vertexSlice = TransientBufferRing.uploadVertices(device, vertexBytes);
            GpuBuffer fallbackVertices = vertexSlice == null
                ? device.createBuffer(() -> "bbs:immediate_vb", GpuBuffer.USAGE_VERTEX, vertexBytes)
                : null;
            GpuBufferSlice indexSlice = hasCustomIndices ? TransientBufferRing.uploadIndices(device, indexBytes) : null;
            GpuBuffer fallbackIndices = hasCustomIndices && indexSlice == null
                ? device.createBuffer(() -> "bbs:immediate_ib", GpuBuffer.USAGE_INDEX, indexBytes)
                : null;

            try (GpuBuffer ownedVertices = fallbackVertices; GpuBuffer ownedIndices = fallbackIndices)
            {
                GpuBufferSlice activeVertices = vertexSlice != null ? vertexSlice : ownedVertices.slice();

                if (indexSlice != null || ownedIndices != null)
                {
                    GpuBuffer indexBuffer = indexSlice != null ? indexSlice.buffer() : ownedIndices;
                    int bytesPerIndex = state.indexType() == IndexType.SHORT ? 2 : 4;
                    int firstIndex = indexSlice != null ? (int) (indexSlice.offset() / bytesPerIndex) : 0;

                    executePass(device, activeVertices, indexBuffer, state.indexType(), firstIndex, state.indexCount(), 0, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);
                }
                else
                {
                    drawSequential(device, activeVertices, topology, state.indexCount(), state.vertexCount(), 0, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);
                }
            }
        }
    }

    public static void drawRetained(GpuBufferSlice vertices, MeshData.DrawState state, RenderPipeline pipeline, List<PreparedRenderType.Texture> layerTextures, Matrix4f modelView, Matrix4f textureMatrix)
    {
        if (vertices == null || state == null || state.vertexCount() <= 0 || pipeline == null)
        {
            return;
        }

        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null)
        {
            return;
        }

        drawSequential(device, vertices, state.primitiveTopology(), state.indexCount(), state.vertexCount(), 0, pipeline, layerTextures, modelView, textureMatrix, false);
    }

    /** Draws vertices that live in a GPU buffer; {@code preserveBlend} as in {@link #draw(MeshData, RenderPipeline, List, Matrix4f, Matrix4f, boolean)}. */
    public static void drawVertices(GpuBufferSlice vertices, int firstVertex, int vertexCount, RenderPipeline pipeline, Matrix4f modelView, Matrix4f textureMatrix, boolean preserveBlend)
    {
        if (vertices == null || vertexCount <= 0 || pipeline == null)
        {
            return;
        }

        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null)
        {
            return;
        }

        PrimitiveTopology topology = pipeline.getPrimitiveTopology();

        if (topology == PrimitiveTopology.QUADS)
        {
            drawSequential(device, vertices, topology, (vertexCount / 4) * 6, vertexCount, firstVertex, pipeline, List.of(), modelView, textureMatrix, preserveBlend);
        }
        else if (turnsWinding(pipeline, topology))
        {
            drawUnindexed(device, vertices, vertexCount, firstVertex, pipeline, List.of(), modelView, textureMatrix, preserveBlend);
        }
        else
        {
            executePass(device, vertices, null, null, 0, vertexCount, firstVertex, pipeline, List.of(), modelView, textureMatrix, preserveBlend);
        }
    }

    /**
     * Draws the triangles of some vertices that live in a GPU buffer in an order of its own.
     *
     * @param order the vertices, three for each triangle
     */
    public static void drawIndexed(GpuBufferSlice vertices, int[] order, RenderPipeline pipeline, List<PreparedRenderType.Texture> layerTextures, Matrix4f modelView, Matrix4f textureMatrix, boolean preserveBlend)
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        if (vertices == null || order.length == 0 || pipeline == null || device == null)
        {
            return;
        }

        ByteBuffer indices = MemoryUtil.memAlloc(order.length * Integer.BYTES);

        try
        {
            for (int vertex : order)
            {
                indices.putInt(vertex);
            }

            indices.flip();

            if (FrontFaceWinding.active(pipeline))
            {
                FrontFaceWinding.reverse(indices, IndexType.INT);
            }

            GpuBufferSlice slice = TransientBufferRing.uploadIndices(device, indices);

            if (slice != null)
            {
                executePass(device, vertices, slice.buffer(), IndexType.INT, FrontFaceWinding.firstIndex(slice), order.length, 0, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);

                return;
            }

            try (GpuBuffer owned = device.createBuffer(() -> "bbs:ordered_ib", GpuBuffer.USAGE_INDEX, indices))
            {
                executePass(device, vertices, owned, IndexType.INT, 0, order.length, 0, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);
            }
        }
        finally
        {
            MemoryUtil.memFree(indices);
        }
    }

    /** Whether a draw of this topology has to turn its triangles for front-face culling (lines and points have no faces). */
    private static boolean turnsWinding(RenderPipeline pipeline, PrimitiveTopology topology)
    {
        return (topology == PrimitiveTopology.TRIANGLES || topology == PrimitiveTopology.QUADS) && FrontFaceWinding.active(pipeline);
    }

    /** A draw with no indices of its own: quads and lines through the sequential buffer of the game, the rest as they come. */
    private static void drawSequential(GpuDevice device, GpuBufferSlice vertices, PrimitiveTopology topology, int indexCount, int vertexCount, int firstVertex,
        RenderPipeline pipeline, List<PreparedRenderType.Texture> layerTextures, Matrix4f modelView, Matrix4f textureMatrix, boolean preserveBlend)
    {
        if (topology == PrimitiveTopology.QUADS || topology == PrimitiveTopology.LINES)
        {
            GpuBufferSlice turned = topology == PrimitiveTopology.QUADS && turnsWinding(pipeline, topology) ? FrontFaceWinding.quads(device, indexCount) : null;

            if (turned != null)
            {
                executePass(device, vertices, turned.buffer(), IndexType.INT, FrontFaceWinding.firstIndex(turned), indexCount, firstVertex, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);

                return;
            }

            RenderSystem.AutoStorageIndexBuffer sequential = RenderSystem.getSequentialBuffer(topology);
            GpuBuffer indices = sequential.getBuffer(indexCount);

            executePass(device, vertices, indices, sequential.type(), 0, indexCount, firstVertex, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);

            return;
        }

        RenderPipeline effective = topology == PrimitiveTopology.TRIANGLES ? PipelineVariants.asTriangles(pipeline) : pipeline;

        if (turnsWinding(effective, topology))
        {
            drawUnindexed(device, vertices, vertexCount, firstVertex, effective, layerTextures, modelView, textureMatrix, preserveBlend);

            return;
        }

        executePass(device, vertices, null, null, 0, vertexCount, firstVertex, effective, layerTextures, modelView, textureMatrix, preserveBlend);
    }

    /** Triangles with no indices, drawn through indices that turn each one; as they come when those do not fit the ring. */
    private static void drawUnindexed(GpuDevice device, GpuBufferSlice vertices, int vertexCount, int firstVertex,
        RenderPipeline pipeline, List<PreparedRenderType.Texture> layerTextures, Matrix4f modelView, Matrix4f textureMatrix, boolean preserveBlend)
    {
        GpuBufferSlice turned = FrontFaceWinding.triangles(device, vertexCount);

        if (turned == null)
        {
            executePass(device, vertices, null, null, 0, vertexCount, firstVertex, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);

            return;
        }

        executePass(device, vertices, turned.buffer(), IndexType.INT, FrontFaceWinding.firstIndex(turned), vertexCount / 3 * 3, firstVertex, pipeline, layerTextures, modelView, textureMatrix, preserveBlend);
    }

    /** A program that writes several targets writes every one that is bound: the mask of the outline has one more while the outline goes around the cubes. */
    private static RenderPipeline matchColorTargets(RenderPipeline pipeline, int bound)
    {
        List<ColorTargetState> declared = pipeline.getColorTargetStates();

        if (declared.size() < 2 || declared.size() >= bound)
        {
            return pipeline;
        }

        List<ColorTargetState> targets = new ArrayList<>(declared);

        while (targets.size() < bound)
        {
            targets.add(declared.get(declared.size() - 1));
        }

        return PipelineVariants.withColorTargets(pipeline, targets);
    }

    private static void executePass(GpuDevice device, GpuBufferSlice vertices, GpuBuffer indexBuffer, IndexType indexType,
        int firstIndex, int count, int firstVertex, RenderPipeline pipeline, List<PreparedRenderType.Texture> layerTextures,
        Matrix4f modelView, Matrix4f textureMatrix, boolean preserveBlend)
    {
        pipeline = BBSRendering.resolveImmediatePipeline(pipeline);

        TargetViews target = resolveTarget();

        if (target == null || target.colors.isEmpty())
        {
            return;
        }

        GpuTextureView primaryColor = target.colors.get(0);

        if (primaryColor == null || primaryColor.isClosed())
        {
            return;
        }

        int targetWidth = primaryColor.getWidth(0);
        int targetHeight = primaryColor.getHeight(0);

        if (targetWidth <= 0 || targetHeight <= 0)
        {
            return;
        }

        int[] scissor = resolveClampedScissor(targetWidth, targetHeight);

        if (scissor != null && (scissor[2] <= 0 || scissor[3] <= 0))
        {
            return;
        }

        int[] viewport = resolveClampedViewport(targetWidth, targetHeight);

        if (viewport != null && (viewport[2] <= 0 || viewport[3] <= 0))
        {
            return;
        }

        boolean hasDepth = target.depth != null && !target.depth.isClosed();
        List<GpuFormat> colorFormats = new ArrayList<>(target.colors.size());

        for (GpuTextureView color : target.colors)
        {
            colorFormats.add(color.texture().getFormat());
        }

        RenderPassLayout layout = resolveLayout(colorFormats, hasDepth ? target.depth.texture().getFormat() : null);
        RenderPipeline resolved = hasDepth ? pipeline : PipelineVariants.colorOnly(pipeline);

        if ((!GlState.isCullEnabled() || GlState.isForceDoubleSided()) && resolved.isCull())
        {
            resolved = PipelineVariants.doubleSided(resolved);
        }

        Boolean depthWriteOverride = GlState.getDepthWriteOverride();
        Boolean colorWriteOverride = GlState.getColorWriteOverride();

        if (depthWriteOverride != null || colorWriteOverride != null)
        {
            boolean defaultDepthWrite = resolved.getDepthStencilState() != null && resolved.getDepthStencilState().writeDepth();
            boolean defaultColorWrite = resolved.getColorTargetStates().isEmpty() || resolved.getColorTargetStates().get(0).writeMask() != 0;
            boolean targetDepthWrite = hasDepth && (depthWriteOverride != null ? depthWriteOverride : defaultDepthWrite);
            boolean targetColorWrite = colorWriteOverride != null ? colorWriteOverride : defaultColorWrite;

            if (targetDepthWrite != defaultDepthWrite || targetColorWrite != defaultColorWrite)
            {
                resolved = PipelineVariants.get(resolved, targetDepthWrite, targetColorWrite, false);
            }
        }

        if (hasDepth)
        {
            resolved = applyDepthAndOffsetOverrides(resolved);
        }

        if (preserveBlend)
        {
            resolved = applyBlendOverrides(resolved);
        }

        /* The targets of a program that writes several of its own (the mask of the outline) are not the ones of the buffer of a framebuffer form */
        if (resolved.getColorTargetStates().size() < 2 && (FramebufferEmission.inFill() || FramebufferEmission.filling()))
        {
            List<ColorTargetState> mrtTargets = FramebufferEmission.prepareVulkanDraw(resolved, target.colors.size());

            if (mrtTargets != null)
            {
                resolved = PipelineVariants.withColorTargets(resolved, mrtTargets);
            }
        }

        resolved = matchColorTargets(resolved, target.colors.size());

        boolean irisLoaded = BBSRendering.isIrisLoaded();
        boolean useIris = irisLoaded
            && !BBSRendering.isRenderingIsolatedContent()
            && target.mainTarget
            && IrisUtils.hasShaderOverride(resolved);

        CompiledRenderPipeline compiled = null;
        RenderPipeline holed = useIris || HoleScope.picture() == null ? null : PipelineVariants.withHoles(resolved);

        if (holed != null)
        {
            compiled = compile(holed, layout, false, irisLoaded);

            if (compiled == null)
            {
                /* One written in a way of its own, by a resource pack or another mod */
                HoleSources.failed(resolved);
            }
            else
            {
                resolved = holed;
            }
        }

        if (compiled == null)
        {
            compiled = compile(resolved, layout, useIris, irisLoaded);
        }

        if (compiled == null)
        {
            return;
        }

        Matrix4f scopeModelView = modelView != null ? modelView : ShaderDrawScope.getCurrentModelView();
        Matrix4f effectiveModelView = scopeModelView != null ? scopeModelView : RenderSystem.getModelViewMatrixCopy();
        Matrix4f effectiveTexMat = new Matrix4f(textureMatrix != null ? textureMatrix : new Matrix4f()).mul(ShaderDrawScope.getTextureMatrix());
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().writeTransform(
            effectiveModelView,
            new Vector4f(ShaderDrawScope.getColor()),
            new Vector3f(),
            effectiveTexMat
        );

        BBSUniforms.MODEL.set("ViewRotationMat", InverseView.get());
        /* Ensure fallback 1x1 texture is uploaded before opening a RenderPass (RenderPearl forbids writeToTexture mid-pass). */
        getWhitePixel();

        if (useIris)
        {
            IrisUtils.updateAlbedo(resolveAlbedoView(layerTextures));
        }

        CommandEncoder encoder = device.createCommandEncoder();

        try (RenderPass pass = (useIris || !irisLoaded)
            ? openPass(encoder, layout, target, hasDepth)
            : IrisUtils.withoutShaderOverride(() -> openPass(encoder, layout, target, hasDepth)))
        {
            if (viewport != null && !(useIris && BBSRendering.isIrisShadowPass()))
            {
                pass.setViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            }

            if (scissor != null && !(useIris && BBSRendering.isIrisShadowPass()))
            {
                pass.enableScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
            }

            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(compiled);
            bindPipelineUniforms(pass, resolved, dynamicTransforms, layerTextures);
            pass.setVertexBuffer(0, vertices);

            if (indexBuffer != null && indexType != null)
            {
                pass.setIndexBuffer(indexBuffer, indexType);
                pass.drawIndexed(count, 1, firstIndex, firstVertex, 0);
            }
            else
            {
                pass.draw(count, 1, firstVertex, 0);
            }
        }
    }

    private static CompiledRenderPipeline compile(RenderPipeline pipeline, RenderPassLayout layout, boolean useIris, boolean irisLoaded)
    {
        RenderPassLayout.Subpass subpass = layout.subpass(0);

        return useIris || !irisLoaded
            ? RenderSystem.getCompiledPipelineNullable(pipeline, subpass)
            : IrisCustomPass.run(() -> IrisUtils.withoutShaderOverride(() -> RenderSystem.getCompiledPipelineNullable(pipeline, subpass)));
    }

    /** Whether a shader pack draws with a program of its own what is drawn now with a pipeline. */
    public static boolean isPackDraw(RenderPipeline pipeline)
    {
        return BBSRendering.isIrisLoaded() && !BBSRendering.isRenderingIsolatedContent() && isMainTarget() && IrisUtils.hasShaderOverride(pipeline);
    }

    private static RenderPipeline applyDepthAndOffsetOverrides(RenderPipeline pipeline)
    {
        Boolean depthTest = GlState.getDepthTestOverride();
        CompareOp depthFunc = GlState.getDepthFuncOverride();
        Boolean polyOffset = GlState.getPolygonOffsetEnabled();

        if (depthTest == null && depthFunc == null && polyOffset == null)
        {
            return pipeline;
        }

        DepthStencilState current = pipeline.getDepthStencilState();
        CompareOp baseOp = current != null ? current.depthTest() : CompareOp.ALWAYS_PASS;
        boolean baseWrite = current != null && current.writeDepth();
        float baseScale = current != null ? current.depthBiasScaleFactor() : 0F;
        float baseConstant = current != null ? current.depthBiasConstant() : 0F;

        CompareOp targetOp;

        if (Boolean.FALSE.equals(depthTest))
        {
            targetOp = CompareOp.ALWAYS_PASS;
        }
        else if (depthFunc != null)
        {
            targetOp = depthFunc;
        }
        else if (Boolean.TRUE.equals(depthTest) && baseOp == CompareOp.ALWAYS_PASS)
        {
            targetOp = DepthConvention.CLOSER_OR_EQUAL;
        }
        else
        {
            targetOp = baseOp;
        }

        float targetScale = polyOffset == null ? baseScale : (polyOffset ? GlState.getPolygonOffsetFactor() : 0F);
        float targetConstant = polyOffset == null ? baseConstant : (polyOffset ? GlState.getPolygonOffsetUnits() : 0F);

        return PipelineVariants.withDepthStencil(pipeline, targetOp, baseWrite, targetScale, targetConstant);
    }

    private static RenderPipeline applyBlendOverrides(RenderPipeline pipeline)
    {
        Boolean blendEnabled = GlState.getBlendEnabledOverride();
        BlendFunction blendFunc = GlState.getBlendFunctionOverride();

        if (Boolean.FALSE.equals(blendEnabled))
        {
            return PipelineVariants.withoutBlend(pipeline);
        }

        if (blendFunc != null)
        {
            return PipelineVariants.withBlend(pipeline, blendFunc);
        }

        if (Boolean.TRUE.equals(blendEnabled)
            && !pipeline.getColorTargetStates().isEmpty()
            && pipeline.getColorTargetStates().get(0).blendFunction().isEmpty())
        {
            return PipelineVariants.withBlend(pipeline, BlendFunction.TRANSLUCENT);
        }

        return pipeline;
    }

    private static void bindPipelineUniforms(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice dynamicTransforms, List<PreparedRenderType.Texture> layerTextures)
    {
        Minecraft client = Minecraft.getInstance();
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        for (BindGroupLayout.UniformDescription uniform : BindGroupLayout.flattenUniforms(pipeline.getBindGroupLayouts()))
        {
            String name = uniform.name();

            if ("DynamicTransforms".equals(name))
            {
                pass.setUniform(name, dynamicTransforms);
            }
            else if (uniform.type() == UniformType.COMBINED_IMAGE_SAMPLER)
            {
                PreparedRenderType.Texture layerTex = findLayerTexture(layerTextures, name);

                if (layerTex != null && layerTex.textureView() != null && !layerTex.textureView().isClosed())
                {
                    pass.setUniform(name, layerTex.textureView(), layerTex.sampler() != null ? layerTex.sampler() : nearest);
                    continue;
                }

                bindNamedSampler(pass, name, client, nearest, linear);
            }
        }
    }

    private static void bindNamedSampler(RenderPass pass, String name, Minecraft client, GpuSampler nearest, GpuSampler linear)
    {
        if ("bbsMaskTexture".equals(name))
        {
            TextureHandle mask = ShaderDrawScope.getMaskTexture();

            if (mask != null && mask.textureView() != null && !mask.textureView().isClosed())
            {
                pass.setUniform(name, mask.textureView(), mask.sampler() != null ? mask.sampler() : linear);

                return;
            }
        }

        if (HoleSourcePatch.SAMPLER.equals(name) && HoleScope.picture() != null)
        {
            pass.setUniform(name, HoleScope.picture(), nearest);

            return;
        }

        int unit = parseSamplerUnit(name);

        if (unit >= 0)
        {
            TextureHandle bound = ShaderDrawScope.getBoundTexture(unit);

            if (bound != null && bound.textureView() != null && !bound.textureView().isClosed())
            {
                pass.setUniform(name, bound.textureView(), bound.sampler() != null ? bound.sampler() : nearest);

                return;
            }

            if (unit == 1 && client.gameRenderer != null)
            {
                GpuTextureView overlay = client.gameRenderer.overlayTexture().getTextureView();

                if (overlay != null && !overlay.isClosed())
                {
                    pass.setUniform(name, overlay, nearest);

                    return;
                }
            }
            else if (unit == 2 && client.gameRenderer != null)
            {
                GpuTextureView lightmap = client.gameRenderer.lightmap();

                if (lightmap != null && !lightmap.isClosed())
                {
                    pass.setUniform(name, lightmap, linear);

                    return;
                }
            }
        }

        Texture fallback = getWhitePixel();

        if (fallback != null && fallback.textureView() != null && !fallback.textureView().isClosed())
        {
            pass.setUniform(name, fallback.textureView(), nearest);
        }
    }

    private static PreparedRenderType.Texture findLayerTexture(List<PreparedRenderType.Texture> textures, String name)
    {
        if (textures == null || textures.isEmpty())
        {
            return null;
        }

        for (PreparedRenderType.Texture texture : textures)
        {
            if (name.equals(texture.name()))
            {
                return texture;
            }
        }

        return null;
    }

    private static int parseSamplerUnit(String name)
    {
        if (name != null && name.startsWith("Sampler") && name.length() == 8)
        {
            char c = name.charAt(7);

            if (c >= '0' && c <= '7')
            {
                return c - '0';
            }
        }

        return -1;
    }

    /**
     * Returns the 1x1 white fallback texture without creating it, or null when it
     * does not exist yet. For callers that run inside an open render pass, where
     * RenderPearl forbids the texture upload that {@link #getWhitePixel()} may do.
     */
    public static Texture peekWhitePixel()
    {
        return whitePixel != null && whitePixel.isValid() ? whitePixel : null;
    }

    /** Returns the 1x1 white fallback texture, uploading it first if needed. Never call inside a render pass. */
    public static Texture getWhitePixel()
    {
        if (whitePixel == null || !whitePixel.isValid())
        {
            Pixels pixels = Pixels.fromSize(1, 1);

            pixels.setColor(0, 0, new Color(1F, 1F, 1F, 1F));
            pixels.rewindBuffer();

            whitePixel = new Texture();
            whitePixel.setFilter(FilterMode.NEAREST);
            whitePixel.uploadTexture(pixels);
        }

        return whitePixel;
    }

    private static int[] resolveClampedViewport(int targetWidth, int targetHeight)
    {
        if (!GlState.hasViewport())
        {
            return null;
        }

        int[] vp = GlState.getViewport();

        if (vp[0] == 0 && vp[1] == 0 && vp[2] == targetWidth && vp[3] == targetHeight)
        {
            return null;
        }

        return clampRect(vp[0], vp[1], vp[2], vp[3], targetWidth, targetHeight);
    }

    private static int[] resolveClampedScissor(int targetWidth, int targetHeight)
    {
        ScissorState layer = RenderTypeDrawScissor.get();

        if (layer.enabled())
        {
            return clampRect(layer.x(), layer.y(), layer.width(), layer.height(), targetWidth, targetHeight);
        }

        if (GlState.isScissorEnabled())
        {
            int[] box = GlState.getScissorBox();

            return clampRect(box[0], box[1], box[2], box[3], targetWidth, targetHeight);
        }

        return null;
    }

    private static int[] clampRect(int x, int y, int width, int height, int maxWidth, int maxHeight)
    {
        int x1 = Math.max(0, Math.min(maxWidth, x));
        int y1 = Math.max(0, Math.min(maxHeight, y));
        int x2 = Math.max(x1, Math.min(maxWidth, x + Math.max(0, width)));
        int y2 = Math.max(y1, Math.min(maxHeight, y + Math.max(0, height)));

        return new int[] {x1, y1, x2 - x1, y2 - y1};
    }

    private static RenderPass openPass(CommandEncoder encoder, RenderPassLayout layout, TargetViews target, boolean hasDepth)
    {
        if (target.colors.size() == 1)
        {
            GpuTextureView primary = target.colors.get(0);

            return hasDepth
                ? encoder.createRenderPass(() -> "BBS draw", layout, primary, Optional.empty(), target.depth, OptionalDouble.empty())
                : encoder.createRenderPass(() -> "BBS draw", layout, primary, Optional.empty());
        }

        RenderPassDescriptor.Builder desc = RenderPassDescriptor.builder(() -> "BBS draw", layout);

        for (GpuTextureView color : target.colors)
        {
            desc.withAttachment(color);
        }

        if (hasDepth)
        {
            desc.withAttachment(target.depth);
        }

        return encoder.createRenderPass(desc.build());
    }

    private static GpuTextureView resolveAlbedoView(List<PreparedRenderType.Texture> layerTextures)
    {
        PreparedRenderType.Texture layerTex = findLayerTexture(layerTextures, "Sampler0");

        if (layerTex != null && layerTex.textureView() != null && !layerTex.textureView().isClosed())
        {
            return layerTex.textureView();
        }

        TextureHandle bound = ShaderDrawScope.getBoundTexture(0);

        if (bound != null && bound.textureView() != null && !bound.textureView().isClosed())
        {
            return bound.textureView();
        }

        return null;
    }

    /**
     * The size in pixels of the area a draw fills right now, as {@code {width, height}}: the viewport when one is set,
     * otherwise the whole target; null when there is no target to draw into.
     */
    public static int[] targetSize()
    {
        TargetViews target = resolveTarget();
        GpuTextureView color = target != null && !target.colors.isEmpty() ? target.colors.get(0) : null;

        if (color == null || color.isClosed())
        {
            return null;
        }

        int width = color.getWidth(0);
        int height = color.getHeight(0);
        int[] viewport = resolveClampedViewport(width, height);

        return viewport != null ? new int[] {viewport[2], viewport[3]} : new int[] {width, height};
    }

    /** @return how many pixels high what is drawn on now is */
    public static int getTargetHeight()
    {
        TargetViews target = resolveTarget();

        return target == null ? 1 : target.colors().get(0).getHeight(0);
    }

    public static boolean isMainTarget()
    {
        TargetViews target = resolveTarget();

        return target != null && target.mainTarget;
    }

    private static TargetViews resolveTarget()
    {
        Minecraft client = Minecraft.getInstance();
        RenderTarget main = client.gameRenderer != null ? client.gameRenderer.mainRenderTarget() : null;
        Framebuffer fb = Framebuffer.current();

        if (fb != null)
        {
            List<GpuTextureView> colors = fb.getColorTextureViews();

            if (!colors.isEmpty())
            {
                return new TargetViews(colors, fb.getDepthTextureView(), false);
            }
        }

        OffscreenTarget offscreen = OffscreenTarget.current();

        if (offscreen != null && offscreen.colorView() != null)
        {
            return new TargetViews(List.of(offscreen.colorView()), offscreen.depthView(), false);
        }

        RenderTarget mcBound = Framebuffer.currentMinecraft();

        if (mcBound != null && mcBound.getColorTextureView() != null)
        {
            boolean isMain = main != null && mcBound.getColorTexture() == main.getColorTexture();

            return new TargetViews(List.of(mcBound.getColorTextureView()), mcBound.getDepthTextureView(), isMain);
        }

        if (main != null && main.getColorTextureView() != null)
        {
            return new TargetViews(List.of(main.getColorTextureView()), main.getDepthTextureView(), true);
        }

        return null;
    }

    private static RenderPassLayout resolveLayout(List<GpuFormat> colorFormats, GpuFormat depthFormat)
    {
        if (colorFormats.size() == 1 && colorFormats.get(0) == GpuFormat.RGBA8_UNORM)
        {
            if (depthFormat == null)
            {
                return RenderPassLayouts.COLOR_ONLY;
            }

            if (depthFormat == GpuFormat.D32_FLOAT)
            {
                return RenderPassLayouts.COLOR_DEPTH;
            }
        }

        return CUSTOM_LAYOUTS.computeIfAbsent(new LayoutKey(List.copyOf(colorFormats), depthFormat), (key) ->
        {
            int count = key.colors().size();
            GpuFormat first = key.colors().get(0);
            GpuFormat[] rest = new GpuFormat[(count - 1) + (key.depth() != null ? 1 : 0)];

            for (int i = 1; i < count; i++)
            {
                rest[i - 1] = key.colors().get(i);
            }

            if (key.depth() != null)
            {
                rest[count - 1] = key.depth();
            }

            return RenderPassLayout.simple("BBS MRT " + key.colors() + "+" + key.depth(), first, rest);
        });
    }

    private record LayoutKey(List<GpuFormat> colors, GpuFormat depth)
    {}

    private record TargetViews(List<GpuTextureView> colors, GpuTextureView depth, boolean mainTarget)
    {}
}
