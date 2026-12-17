package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.mixin.client.GlGpuBufferAccessor;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlConst;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import com.mojang.renderpearl.backend.opengl.VertexArray;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;

/** Immediate BBS geometry keeps the caller's framebuffer, viewport and texture bindings. */
public final class ImmediateDraw
{
    public static void draw(MeshData buffer, RenderPipeline pipeline)
    {
        if (!GlState.isOpenGl())
        {
            RenderPearlDraw.draw(buffer, BBSRendering.resolveImmediatePipeline(pipeline), List.of(), RenderSystem.getModelViewMatrixCopy(), new Matrix4f());

            return;
        }

        draw(buffer, pipeline, BBSRendering.getImmediateProgram(pipeline));
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, GlProgram shader)
    {
        draw(buffer, pipeline, shader, false);
    }

    /**
     * Draws with the layer's pipeline, binding the textures its render setup declares and
     * applying its depth and cull state the way the layer's own render pass would.
     */
    public static void draw(MeshData buffer, RenderType layer, boolean doubleSided)
    {
        draw(buffer, layer, doubleSided, RenderPipelineUtils.pipeline(layer));
    }

    /** Keeps the layer textures and transforms while applying scoped pipeline state. */
    public static void draw(MeshData buffer, RenderType layer, boolean doubleSided, RenderPipeline pipeline)
    {
        if (!GlState.isOpenGl())
        {
            RenderSetupAccessor setup = (RenderSetupAccessor) (Object) ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup();
            Matrix4f modelView = RenderSystem.getModelViewMatrixCopy();
            Consumer<Matrix4f> layering = setup.bbs$getLayeringTransform().getModifier();

            if (layering != null)
            {
                layering.accept(modelView);
            }

            RenderPipeline effective = doubleSided ? PipelineVariants.doubleSided(pipeline) : pipeline;

            RenderPearlDraw.draw(buffer, effective, LayerTextures.of(layer), modelView, setup.bbs$getTextureTransform().createMatrix());

            return;
        }

        if (BBSRendering.isIrisWorldShadersEnabled() && !BBSRendering.isRenderingOffscreen()
            && !StencilFormFramebuffer.isPickPassActive() && !doubleSided && pipeline == RenderPipelineUtils.pipeline(layer)
            && pipeline.getLocation().getNamespace().equals("minecraft"))
        {
            /* Iris configures PBR resources and render targets through the native pass, not just its program. */
            drawVanillaLayer(buffer, layer);

            return;
        }
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean polygonOffset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        float offsetFactor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR);
        float offsetUnits = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);

        try (RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            applyDepthStencil(pipeline.getDepthStencilState());

            if (pipeline.isCull() && !doubleSided)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }

            RenderSetupAccessor setup = (RenderSetupAccessor) (Object) ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup();
            Matrix4f modelView = RenderSystem.getModelViewMatrixCopy();

            /* Decals such as shadows and glints are nudged toward the camera like vanilla layers. */
            Consumer<Matrix4f> layering = setup.bbs$getLayeringTransform().getModifier();

            if (layering != null)
            {
                layering.accept(modelView);
            }

            draw(buffer, pipeline, BBSRendering.getImmediateProgram(pipeline), false, LayerTextures.of(layer), modelView, setup.bbs$getTextureTransform().createMatrix());
        }
        finally
        {
            if (cull)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }

            GlState._polygonOffset(offsetFactor, offsetUnits);

            if (polygonOffset)
            {
                GlState._enablePolygonOffset();
            }
            else
            {
                GlState._disablePolygonOffset();
            }
        }
    }

    private static void drawVanillaLayer(MeshData buffer, RenderType layer)
    {
        try (buffer; RenderPassState state = new RenderPassState())
        {
            PreparedRenderType prepared = layer.prepare();
            MeshData.DrawState parameters = buffer.drawState();
            RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(parameters.primitiveTopology());
            GpuBuffer indexBuffer = indices.getBuffer(parameters.indexCount());
            RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();

            try (GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "bbs:vanilla_layer", GpuBuffer.USAGE_VERTEX, buffer.vertexBuffer());
                 RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                     () -> "BBS vanilla layer", RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()))
            {
                RenderSystem.bindDefaultUniforms(pass);
                prepared.drawFromBuffer(new StagedVertexBuffer.ExecuteInfo(vertices, indexBuffer, indices.type(),
                    0, 0, parameters.indexCount(), parameters.primitiveTopology()), pass);
            }
        }
    }

    private static void applyDepthStencil(DepthStencilState state)
    {
        if (state == null)
        {
            GlState._disableDepthTest();

            return;
        }

        GlState._enableDepthTest();
        GlState._depthFunc(GlConst.toGl(state.depthTest()));
        GlState._depthMask(state.writeDepth());

        /* Decals such as shadows rely on the pipeline's depth bias to avoid z-fighting. */
        if (state.depthBiasScaleFactor() != 0F || state.depthBiasConstant() != 0F)
        {
            GlState._enablePolygonOffset();
            GlState._polygonOffset(state.depthBiasScaleFactor(), state.depthBiasConstant());
        }
        else
        {
            GlState._disablePolygonOffset();
        }
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, GlProgram shader, boolean preserveBlend)
    {
        draw(buffer, pipeline, shader, preserveBlend, List.of(), RenderSystem.getModelViewMatrixCopy(), new Matrix4f());
    }

    private static void draw(MeshData buffer, RenderPipeline pipeline, GlProgram shader, boolean preserveBlend, List<PreparedRenderType.Texture> textures, Matrix4f modelView, Matrix4f textureMatrix)
    {
        if (!GlState.isOpenGl())
        {
            RenderPearlDraw.draw(buffer, BBSRendering.resolveImmediatePipeline(pipeline), textures, modelView, textureMatrix, preserveBlend);

            return;
        }

        try (buffer)
        {
            if (shader == null || shader.getProgramId() <= 0)
            {
                return;
            }
            boolean blendEnabled = !preserveBlend && GL11.glIsEnabled(GL11.GL_BLEND);
            int srcRgb = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            int dstRgb = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            int srcAlpha = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            int dstAlpha = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            try
            {
                /* Apply pipeline blend and layer Sampler0 before ShaderDrawScope so Iris locks the
                 * pipeline's blend state and binds PBR companions for the layer's actual albedo. */
                if (!preserveBlend)
                {
                    applyBlend(pipeline);
                }
                if (!textures.isEmpty())
                {
                    LayerTextures.bind(textures, IntUnaryOperator.identity());
                }
                VertexFormat meshFormat = pipelineVertexFormat(pipeline);
                try (ShaderDrawScope scope = new ShaderDrawScope(shader, modelView, formatHasLightmap(meshFormat), textureMatrix, !textures.isEmpty()))
                {
                    if (!textures.isEmpty() && !scope.isIrisProgram())
                    {
                        LayerTextures.bind(textures, scope::samplerUnit);
                    }
                    BBSUniforms.MODEL.set("NormalMat", new Matrix3f());
                    MeshData.DrawState parameters = buffer.drawState();
                    VertexFormat format = meshFormat;
                    VertexArray engineArray = engineVertexArray(pipeline, shader);
                    /* Compiling a cold pipeline unbinds the active program; retain the explicit pass shader. */
                    GlState._glUseProgram(shader.getProgramId());

                    if (engineArray != null)
                    {
                        try (GpuBuffer vbo = RenderSystem.getDevice().createBuffer(() -> "bbs:immediate", GpuBuffer.USAGE_VERTEX, buffer.vertexBuffer()))
                        {
                            engineArray.bind(new GpuBufferSlice[] {vbo.slice()});
                            scope.flushUniforms();
                            drawElements(parameters);
                        }
                        finally
                        {
                            GlState._glBindVertexArray(0);
                        }

                        return;
                    }

                    int vao = GL30.glGenVertexArrays();
                    try (GpuBuffer vbo = RenderSystem.getDevice().createBuffer(() -> "bbs:immediate", GpuBuffer.USAGE_VERTEX, buffer.vertexBuffer()))
                    {
                        GL30.glBindVertexArray(vao);
                        int vertexBuffer = ((GlGpuBufferAccessor) vbo).bbs$getId();
                        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer);
                        bindAttributes(shader, format);
                        scope.flushUniforms();
                        drawElements(parameters);
                    }
                    finally
                    {
                        GL30.glDeleteVertexArrays(vao);
                    }
                }
            }
            finally
            {
                if (!preserveBlend)
                {
                    if (blendEnabled)
                    {
                        GlState._enableBlend(0);
                    }
                    else
                    {
                        GlState._disableBlend(0);
                    }
                    GlState._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
                }
            }
        }
    }

    private static void applyBlend(RenderPipeline pipeline)
    {
        ColorTargetState targetState = pipeline.getColorTargetStates().isEmpty() ? null : pipeline.getColorTargetStates().get(0);
        if (targetState != null && targetState.blendFunction().isPresent() && !StencilFormFramebuffer.isPickPassActive())
        {
            BlendFunction blend = targetState.blendFunction().get();
            GlState._enableBlend(0);
            GlState._blendFuncSeparate(
                GlConst.toGl(blend.color().sourceFactor()), GlConst.toGl(blend.color().destFactor()),
                GlConst.toGl(blend.alpha().sourceFactor()), GlConst.toGl(blend.alpha().destFactor()));
        }
        else
        {
            GlState._disableBlend(0);
        }
    }

    /**
     * The engine's vertex array for the pipeline when the shader is that pipeline's program.
     * Since 26.3 attribute locations depend on the shader's defines (e.g. item shaders move
     * Normal after UV3), so only the engine's own reflection binds them reliably.
     *
     * <p>Not for a BBS pipeline whose binding a shader pack extended (Iris swaps ENTITY for its
     * own format while the pack is active): that array does not match the attributes of the BBS
     * program, which then reads garbage vertices (a flat form drawn edge-on, as thin slivers).
     * Binding by name from the mesh's own format is correct there.</p>
     */
    private static VertexArray engineVertexArray(RenderPipeline pipeline, GlProgram shader)
    {
        if (BBSRendering.isIrisLoaded() && IrisUtils.isIrisProgram(shader))
        {
            return null;
        }

        if (BBSRendering.isIrisLoaded()
            && BBSMod.MOD_ID.equals(pipeline.getLocation().getNamespace())
            && !pipeline.getVertexFormatBindings().isEmpty()
            && IrisUtils.isExtendedVertexFormat(pipeline.getVertexFormatBinding(0)))
        {
            return null;
        }

        CompiledRenderPipeline compiled = BBSShaders.getCompiledPipeline(pipeline);

        if (compiled instanceof FrontendRenderPipeline frontend
            && frontend.backendRenderPipeline() instanceof GlRenderPipeline gl
            && gl.program() == shader)
        {
            return gl.vertexArray();
        }

        return null;
    }

    /**
     * Pipeline programs decompiled from SPIR-V (26.3) name attributes {@code _vert_input_NN}
     * after their location, the element's index in the vertex format; shader pack programs
     * keep the source names, which Iris may prefix.
     */
    private static int attributeLocation(GlProgram shader, String name, int element)
    {
        int id = shader.getProgramId();
        int index = GL20.glGetAttribLocation(id, name);

        if (index < 0)
        {
            index = GL20.glGetAttribLocation(id, "iris_" + name);
        }

        if (index < 0)
        {
            index = GL20.glGetAttribLocation(id, String.format(Locale.ROOT, "_vert_input_%02d", element));
        }

        return index;
    }

    /** Owns an uploaded vertex buffer; the source MeshData may be released immediately. */
    public static final class Mesh implements AutoCloseable
    {
        private final MeshData.DrawState parameters;
        private GpuBuffer buffer;

        private Mesh(MeshData built)
        {
            this.parameters = built.drawState();
            this.buffer = RenderSystem.getDevice().createBuffer(() -> "bbs:retained", GpuBuffer.USAGE_VERTEX, built.vertexBuffer());
        }

        @Override
        public void close()
        {
            if (this.buffer != null)
            {
                this.buffer.close();
            }
            this.buffer = null;
        }
    }

    public static Mesh upload(MeshData buffer)
    {
        try (buffer)
        {
            return new Mesh(buffer);
        }
    }

    /** Draws retained geometry without re-uploading vertices or changing the render target. */
    public static void draw(Mesh mesh, RenderPipeline pipeline, GlProgram shader, Matrix4f modelView)
    {
        draw(mesh, pipeline, shader, modelView, null);
    }

    /** Retained layer geometry keeps the layer's atlas sampler as well as its texture. */
    public static void draw(Mesh mesh, RenderPipeline pipeline, GlProgram shader, Matrix4f modelView, RenderType layer)
    {
        if (!GlState.isOpenGl())
        {
            if (mesh.buffer == null || pipeline == null)
            {
                return;
            }

            List<PreparedRenderType.Texture> layerTextures = layer != null ? LayerTextures.of(layer) : List.of();

            RenderPearlDraw.drawRetained(mesh.buffer.slice(), mesh.parameters, pipeline, layerTextures, modelView, null);

            return;
        }

        if (mesh.buffer == null || shader == null || shader.getProgramId() <= 0)
        {
            return;
        }

        if (layer != null)
        {
            LayerTextures.bindSampler0(layer);
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader, modelView, true, new Matrix4f(), layer != null))
        {
            if (layer != null && !scope.isIrisProgram())
            {
                scope.bindLayerTexture(layer);
            }

            VertexArray engineArray = engineVertexArray(pipeline, shader);
            GlState._glUseProgram(shader.getProgramId());
            if (engineArray != null)
            {
                try
                {
                    engineArray.bind(new GpuBufferSlice[] {mesh.buffer.slice()});
                    scope.flushUniforms();
                    drawElements(mesh.parameters);
                }
                finally
                {
                    GlState._glBindVertexArray(0);
                }
                return;
            }

            int vao = GL30.glGenVertexArrays();
            try
            {
                GL30.glBindVertexArray(vao);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, ((GlGpuBufferAccessor) mesh.buffer).bbs$getId());
                bindAttributes(shader, pipelineVertexFormat(pipeline));
                scope.flushUniforms();
                drawElements(mesh.parameters);
            }
            finally
            {
                GL30.glDeleteVertexArrays(vao);
            }
        }
    }

    private static void bindAttributes(GlProgram shader, VertexFormat format)
    {
        List<VertexFormatElement> elements = format.getElements();
        for (int i = 0; i < elements.size(); i++)
        {
            VertexFormatElement element = elements.get(i);
            int index = attributeLocation(shader, element.name(), i);
            if (index < 0)
            {
                continue;
            }
            GpuFormat gpuFormat = element.format();
            int type = GlConst.toGlType(gpuFormat);
            int externalId = GlConst.toGlExternalId(gpuFormat);
            if (GlConst.isGlFormatInteger(externalId))
            {
                GL30.glVertexAttribIPointer(index, gpuFormat.componentCount(), type, format.getVertexSize(), element.offset());
            }
            else
            {
                boolean normalized = GlConst.isFormatNormalized(gpuFormat);
                GL20.glVertexAttribPointer(index, gpuFormat.componentCount(), type, normalized, format.getVertexSize(), element.offset());
            }
            GL20.glEnableVertexAttribArray(index);
        }

    }

    private static VertexFormat pipelineVertexFormat(RenderPipeline pipeline)
    {
        return pipeline.getVertexFormatBindings().isEmpty() ? DefaultVertexFormat.POSITION_COLOR : pipeline.getVertexFormatBinding(0);
    }

    private static boolean formatHasLightmap(VertexFormat format)
    {
        return format.getElement("UV2") != null;
    }

    private static void drawElements(MeshData.DrawState parameters)
    {
        int[] glintBlend = GlintModelPass.beforeDraw();
        try
        {
            PrimitiveTopology mode = parameters.primitiveTopology();
            if (mode == PrimitiveTopology.QUADS || mode == PrimitiveTopology.LINES)
            {
                RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(mode);
                int id = ((GlGpuBufferAccessor) indices.getBuffer(parameters.indexCount())).bbs$getId();
                GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, id);
                GL11.glDrawElements(GL11.GL_TRIANGLES, parameters.indexCount(), indices.type() == IndexType.SHORT ? GL11.GL_UNSIGNED_SHORT : GL11.GL_UNSIGNED_INT, 0L);
            }
            else
            {
                int primitive = switch (mode)
                {
                    case DEBUG_LINES -> GL11.GL_LINES;
                    case DEBUG_LINE_STRIP -> GL11.GL_LINE_STRIP;
                    case TRIANGLE_STRIP -> GL11.GL_TRIANGLE_STRIP;
                    case TRIANGLE_FAN -> GL11.GL_TRIANGLE_FAN;
                    case POINTS -> GL11.GL_POINTS;
                    default -> GL11.GL_TRIANGLES;
                };
                GL11.glDrawArrays(primitive, 0, parameters.vertexCount());
            }
        }
        finally
        {
            GlintModelPass.afterDraw(glintBlend);
        }
    }
}
