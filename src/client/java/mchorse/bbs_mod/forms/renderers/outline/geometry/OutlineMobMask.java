package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlConst;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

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
    /** The faces of some cuboids that share a texture: the triangles as drawn (three floats a vertex), their UV, the side of every vertex, how many vertices, and what is left out of them, if something is. */
    record Part(int texture, float[] drawn, float[] uvs, int[] faceOf, int count, ShellHoles holes)
    {
        /** With nothing to leave out. */
        Part(int texture, float[] drawn, float[] uvs, int[] faceOf, int count)
        {
            this(texture, drawn, uvs, faceOf, count, null);
        }
    }

    private OutlineMobMask()
    {}

    /** The faces of a mask kept in a buffer of the GPU, in the space they were recorded in: drawn with the matrix of the form, so a frame costs no transform, no upload. */
    static final class Mesh
    {
        private final int vbo;
        private final int vertexCount;
        private final VertexFormat format;

        private Mesh(int vbo, int vertexCount, VertexFormat format)
        {
            this.vbo = vbo;
            this.vertexCount = vertexCount;
            this.format = format;
        }

        /** Frees the buffer. */
        void delete()
        {
            GL15.glDeleteBuffers(this.vbo);
        }
    }

    /** @return the faces of a part kept for {@link #render(Mesh, int, Matrix4f)}, or {@code null} when it has none */
    static Mesh keep(Part part)
    {
        BuiltBuffer built = build(part);

        if (built == null)
        {
            return null;
        }

        try (built)
        {
            BuiltBuffer.DrawParameters params = built.getDrawParameters();
            int vbo = GL15.glGenBuffers();
            int prev = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, built.getBuffer(), GL15.GL_STATIC_DRAW);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prev);

            return new Mesh(vbo, params.vertexCount(), params.format());
        }
    }

    /**
     * @param texture the texture whose transparent texels are left out of the silhouette, or 0 for the whole faces
     * @param model   the matrix that takes the faces of the mesh to the space of the view
     * @param depth   whether the mask keeps the depth of the body too (see {@link OutlineBodyMask#depthOf})
     * @return the id of the texture of the mask, or 0 when it could not be made
     */
    static int render(Mesh mesh, int texture, Matrix4f model, boolean depth)
    {
        ShaderProgram program = BBSShaders.getOutlineGeometry();

        if (program == null)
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
        }, depth);
    }

    /**
     * Draws the faces of a mesh kept on the GPU into the mask that is being made (the body of an item, a block or a structure in the silhouette of a group of forms, see
     * {@link OutlineGroupShells}): it runs inside {@link OutlineBodyMask#render}.
     */
    static void drawInto(Mesh mesh, int texture, Matrix4f model)
    {
        ShaderProgram program = BBSShaders.getOutlineGeometry();

        if (program == null)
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
        ShaderProgram program = BBSShaders.getOutlineGeometry();

        if (program == null || parts.isEmpty())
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

    /**
     * @param depth whether the mask keeps the depth of the body too (see {@link OutlineBodyMask#depthOf})
     * @return the id of the texture of the mask, or 0 when it could not be made
     */
    static int render(List<Part> parts, boolean depth)
    {
        ShaderProgram program = BBSShaders.getOutlineGeometry();

        if (program == null || parts.isEmpty())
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
        }, depth);
    }

    private static void prepare(ShaderProgram program)
    {
        BBSShaders.uniformMatrix3(program, "ViewRotationMat", InverseView.get());
        OutlineGeometryPaint.plain(program);
        OutlineGeometryPaint.lit(program, false);
        OutlineGeometryPaint.mask(program, false);

        GlStateManager._disableCull();
    }

    private static void finish(ShaderProgram program)
    {
        OutlineGeometryPaint.noTexture(program);
        ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
    }

    /** @return the triangles of a part as a buffer, or {@code null} when it has none */
    private static BuiltBuffer build(Part part)
    {
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        for (int i = 0; i < part.count(); i++)
        {
            /* Twice the side is added to the u: the own program reads the side from there */
            builder.vertex(part.drawn()[i * 3], part.drawn()[i * 3 + 1], part.drawn()[i * 3 + 2])
                .color(255, 255, 255, 255)
                .texture(part.uvs()[i * 2] + 2F * part.faceOf()[i], part.uvs()[i * 2 + 1])
                .overlay(ShellHoles.overlayOf(part.holes(), i))
                .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(0F, 1F, 0F);
        }

        return builder.endNullable();
    }

    private static void draw(ShaderProgram program, Part part)
    {
        Mesh mesh = keep(part);

        if (mesh == null)
        {
            return;
        }

        try
        {
            ShellHoles.during(part.holes(), program, () -> submit(program, mesh, part.texture(), new Matrix4f(BBSRendering.getModelViewMatrix())));
        }
        finally
        {
            mesh.delete();
        }
    }

    private static void submit(ShaderProgram program, Mesh mesh, int texture, Matrix4f modelView)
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
        GlStateManager._colorMask(true, true, true, true);

        try (ShaderDrawScope scope = new ShaderDrawScope(program, modelView, false))
        {
            /* Binding the program may leave the GL color mask disabled under a shader pack; enforce it before draw. */
            GL11.glColorMask(true, true, true, true);

            int vao = GL30.glGenVertexArrays();

            try
            {
                GL30.glBindVertexArray(vao);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, mesh.vbo);

                for (VertexFormatElement element : mesh.format.getElements())
                {
                    int index = GL20.glGetAttribLocation(program.getGlRef(), mesh.format.getElementName(element));

                    if (index < 0)
                    {
                        continue;
                    }

                    int type = GlConst.toGl(element.type());

                    if (element.usage() == VertexFormatElement.Usage.UV && element.type() != VertexFormatElement.Type.FLOAT)
                    {
                        GL30.glVertexAttribIPointer(index, element.count(), type, mesh.format.getVertexSize(), mesh.format.getOffset(element));
                    }
                    else
                    {
                        boolean normalized = element.usage() == VertexFormatElement.Usage.COLOR || element.usage() == VertexFormatElement.Usage.NORMAL;

                        GL20.glVertexAttribPointer(index, element.count(), type, normalized, mesh.format.getVertexSize(), mesh.format.getOffset(element));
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
