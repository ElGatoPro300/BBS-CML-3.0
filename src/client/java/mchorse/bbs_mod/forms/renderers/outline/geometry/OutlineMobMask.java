package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlConst;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.List;

/**
 * The silhouette of the body of a mob, for its outline. The body of a mob is drawn by the game, so it cannot be drawn into the mask the model form uses
 * ({@link OutlineBodyMask}); the faces of its cuboids are, flat, with the own program and the texture they were drawn with: the texels the body does not draw (the
 * alpha of the texture) are left out, so the mask follows the body and not the boxes. The shell discards its fragments where the mask is set, which is what the model form gets by
 * drawing its body over the color of the outline: only the silhouette of the whole mob is outlined, and the shell of a limb that sticks out of another one (a joint) or
 * stands behind a nearer part is not seen. Cuboids with no readable UV have no texture, so the whole of their box is covered.
 */
final class OutlineMobMask
{
    /** The faces of some cuboids that share a texture: the triangles as drawn (three floats a vertex), their UV, the side of every vertex and how many vertices. */
    record Part(int texture, float[] drawn, float[] uvs, int[] faceOf, int count)
    {}

    private OutlineMobMask()
    {}

    /** The faces of a mask kept in a buffer of the GPU, in the space they were recorded in: drawn with the matrix of the form, so a frame costs no transform, no upload. */
    static final class Mesh
    {
        private final int vbo;
        private final GpuBuffer gpuBuffer;
        private final int vertexCount;
        private final VertexFormat format;

        private Mesh(int vbo, GpuBuffer gpuBuffer, int vertexCount, VertexFormat format)
        {
            this.vbo = vbo;
            this.gpuBuffer = gpuBuffer;
            this.vertexCount = vertexCount;
            this.format = format;
        }

        /** Frees the buffer. */
        void delete()
        {
            if (this.gpuBuffer != null)
            {
                this.gpuBuffer.close();
            }

            if (this.vbo != 0 && GlState.isOpenGl())
            {
                GL15.glDeleteBuffers(this.vbo);
            }
        }
    }

    /** @return the faces of a part kept for {@link #render(Mesh, int, Matrix4f)}, or {@code null} when it has none */
    static Mesh keep(Part part)
    {
        MeshData built = build(part);

        if (built == null)
        {
            return null;
        }

        try (built)
        {
            MeshData.DrawState params = built.drawState();

            if (!GlState.isOpenGl())
            {
                GpuDevice device = RenderSystem.tryGetDevice();

                if (device == null || built.vertexBuffer() == null || built.vertexBuffer().remaining() == 0)
                {
                    return null;
                }

                GpuBuffer buffer = device.createBuffer(() -> "bbs:outline_mob_mask", GpuBuffer.USAGE_VERTEX, built.vertexBuffer());

                return new Mesh(0, buffer, params.vertexCount(), DefaultVertexFormat.ENTITY);
            }

            int vbo = GL15.glGenBuffers();
            int prev = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, built.vertexBuffer(), GL15.GL_STATIC_DRAW);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prev);

            return new Mesh(vbo, null, params.vertexCount(), DefaultVertexFormat.ENTITY);
        }
    }

    /**
     * @param texture the texture whose transparent texels are left out of the silhouette, or 0 for the whole faces
     * @param model   the matrix that takes the faces of the mesh to the space of the view
     * @return the id of the texture of the mask, or 0 when it could not be made
     */
    static int render(Mesh mesh, int texture, Matrix4f model)
    {
        GlProgram program = BBSShaders.getOutlineGeometry();

        if (program == null && GlState.isOpenGl())
        {
            return 0;
        }

        return OutlineBodyMask.render(() ->
        {
            prepare(program);

            try
            {
                submit(program, mesh, texture, new Matrix4f(BBSRendering.getModelViewMatrix()).mul(model));
            }
            finally
            {
                finish(program);
            }
        });
    }

    /**
     * Draws the faces of a mesh kept on the GPU into the mask that is being made (the body of an item, a block or a structure in the silhouette of a group of forms, see
     * {@link OutlineGroupShells}): it runs inside {@link OutlineBodyMask#render}.
     */
    static void drawInto(Mesh mesh, int texture, Matrix4f model)
    {
        GlProgram program = BBSShaders.getOutlineGeometry();

        if (program == null && GlState.isOpenGl())
        {
            return;
        }

        prepare(program);

        try
        {
            submit(program, mesh, texture, new Matrix4f(BBSRendering.getModelViewMatrix()).mul(model));
        }
        finally
        {
            finish(program);
        }
    }

    /**
     * Draws the faces of a part into the mask that is being made (the body of a mob in the silhouette of a group of forms, see {@link OutlineGroupShells}): it runs inside
     * {@link OutlineBodyMask#render}, which clears the mask once for every body of the group.
     */
    static void drawInto(List<Part> parts)
    {
        GlProgram program = BBSShaders.getOutlineGeometry();

        if ((program == null && GlState.isOpenGl()) || parts.isEmpty())
        {
            return;
        }

        prepare(program);

        try
        {
            for (Part part : parts)
            {
                draw(program, part);
            }
        }
        finally
        {
            finish(program);
        }
    }

    /** @return the id of the texture of the mask, or 0 when it could not be made */
    static int render(List<Part> parts)
    {
        GlProgram program = BBSShaders.getOutlineGeometry();

        if ((program == null && GlState.isOpenGl()) || parts.isEmpty())
        {
            return 0;
        }

        return OutlineBodyMask.render(() ->
        {
            prepare(program);

            try
            {
                for (Part part : parts)
                {
                    draw(program, part);
                }
            }
            finally
            {
                finish(program);
            }
        });
    }

    private static void prepare(GlProgram program)
    {
        BBSShaders.uniformMatrix3(program, "ViewRotationMat", InverseView.get());
        OutlineGeometryPaint.plain(program);
        OutlineGeometryPaint.lit(program, false);
        OutlineGeometryPaint.mask(program, false);

        GlState._disableCull();
    }

    private static void finish(GlProgram program)
    {
        OutlineGeometryPaint.noTexture(program);
        ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
    }

    /** @return the triangles of a part as a buffer, or {@code null} when it has none */
    private static MeshData build(Part part)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.ENTITY);

        for (int i = 0; i < part.count(); i++)
        {
            /* Twice the side is added to the u: the own program reads the side from there */
            builder.addVertex(part.drawn()[i * 3], part.drawn()[i * 3 + 1], part.drawn()[i * 3 + 2])
                .setColor(255, 255, 255, 255)
                .setUv(part.uvs()[i * 2] + 2F * part.faceOf()[i], part.uvs()[i * 2 + 1])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0F, 1F, 0F);
        }

        return builder.build();
    }

    private static void draw(GlProgram program, Part part)
    {
        if (!GlState.isOpenGl())
        {
            MeshData built = build(part);

            if (built == null)
            {
                return;
            }

            try (built)
            {
                submitMesh(program, built, part.texture(), new Matrix4f(BBSRendering.getModelViewMatrix()));
            }

            return;
        }

        Mesh mesh = keep(part);

        if (mesh == null)
        {
            return;
        }

        try
        {
            submit(program, mesh, part.texture(), new Matrix4f(BBSRendering.getModelViewMatrix()));
        }
        finally
        {
            mesh.delete();
        }
    }

    private static void submitMesh(GlProgram program, MeshData built, int texture, Matrix4f modelView)
    {
        OutlineGeometryPaint.noTexture(program);

        if (texture > 0)
        {
            /* The texels the body does not draw are not in the silhouette */
            OutlineGeometryPaint.clip(program);
            ShaderDrawScope.setShaderTexture(0, texture);
        }
        else
        {
            ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
        }

        FramebufferEmission.afterDraw();
        GlState._colorMask(15);

        try (ShaderDrawScope scope = new ShaderDrawScope(program, modelView, false))
        {
            RenderPearlDraw.draw(built, PipelineVariants.doubleSided(PipelineVariants.asTriangles(BBSShaders.outlineGeometryPipeline)), List.of(), modelView, null, false);
        }
    }

    private static void submit(GlProgram program, Mesh mesh, int texture, Matrix4f modelView)
    {
        OutlineGeometryPaint.noTexture(program);

        if (texture > 0)
        {
            /* The texels the body does not draw are not in the silhouette */
            OutlineGeometryPaint.clip(program);
            ShaderDrawScope.setShaderTexture(0, texture);
        }
        else
        {
            ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
        }

        FramebufferEmission.afterDraw();
        GlState._colorMask(15);

        try (ShaderDrawScope scope = new ShaderDrawScope(program, modelView, false))
        {
            if (!GlState.isOpenGl())
            {
                if (mesh.gpuBuffer != null && !mesh.gpuBuffer.isClosed())
                {
                    RenderPearlDraw.drawVertices(mesh.gpuBuffer.slice(), 0, mesh.vertexCount, PipelineVariants.doubleSided(PipelineVariants.asTriangles(BBSShaders.outlineGeometryPipeline)), modelView, null, false);
                }

                return;
            }

            /* Binding the program may leave the GL color mask disabled under a shader pack; enforce it before draw. */
            GL11.glColorMask(true, true, true, true);

            int vao = GL30.glGenVertexArrays();

            try
            {
                GL30.glBindVertexArray(vao);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, mesh.vbo);

                for (VertexFormatElement element : mesh.format.getElements())
                {
                    int index = GL20.glGetAttribLocation(program.getProgramId(), element.name());

                    if (index < 0)
                    {
                        continue;
                    }

                    GpuFormat gpuFormat = element.format();
                    int type = GlConst.toGlType(gpuFormat);
                    int externalId = GlConst.toGlExternalId(gpuFormat);

                    if (GlConst.isGlFormatInteger(externalId))
                    {
                        GL30.glVertexAttribIPointer(index, gpuFormat.componentCount(), type, mesh.format.getVertexSize(), element.offset());
                    }
                    else
                    {
                        boolean normalized = GlConst.isFormatNormalized(gpuFormat);

                        GL20.glVertexAttribPointer(index, gpuFormat.componentCount(), type, normalized, mesh.format.getVertexSize(), element.offset());
                    }

                    GL20.glEnableVertexAttribArray(index);
                }

                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, mesh.vertexCount);
            }
            finally
            {
                GL30.glDeleteVertexArrays(vao);
            }
        }
    }
}
