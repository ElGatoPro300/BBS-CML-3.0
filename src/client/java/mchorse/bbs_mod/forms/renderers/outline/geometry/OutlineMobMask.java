package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.InverseView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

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
        private final VertexBuffer buffer;

        private Mesh(VertexBuffer buffer)
        {
            this.buffer = buffer;
        }

        /** Frees the buffer. */
        void delete()
        {
            this.buffer.close();
        }
    }

    /** @return the faces of a part kept for {@link #render(Mesh, int, Matrix4f)}, or {@code null} when it has none */
    static Mesh keep(Part part)
    {
        RenderedBuffer built = build(part);

        if (built == null)
        {
            return null;
        }

        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);

        buffer.bind();
        buffer.upload(built);
        VertexBuffer.unbind();

        return new Mesh(buffer);
    }

    /**
     * @param texture the texture whose transparent texels are left out of the silhouette, or 0 for the whole faces
     * @param model   the matrix that takes the faces of the mesh to the space of the view
     * @param depth   whether the mask keeps the depth of the body too (see {@link OutlineBodyMask#depthOf})
     * @return the id of the texture of the mask, or 0 when it could not be made
     */
    static int render(Mesh mesh, int texture, Matrix4f model, boolean depth)
    {
        ShaderInstance program = BBSShaders.getOutlineGeometry();

        if (program == null)
        {
            return 0;
        }

        return OutlineBodyMask.render(() ->
        {
            prepare(program);

            try
            {
                submit(program, mesh.buffer, texture, new Matrix4f(RenderSystem.getModelViewMatrix()).mul(model));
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
        ShaderInstance program = BBSShaders.getOutlineGeometry();

        if (program == null)
        {
            return;
        }

        prepare(program);

        try
        {
            submit(program, mesh.buffer, texture, new Matrix4f(RenderSystem.getModelViewMatrix()).mul(model));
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
        ShaderInstance program = BBSShaders.getOutlineGeometry();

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
        ShaderInstance program = BBSShaders.getOutlineGeometry();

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

    private static void prepare(ShaderInstance program)
    {
        Uniform view = program.getUniform("ViewRotationMat");

        if (view != null)
        {
            view.set(InverseView.get());
        }

        OutlineGeometryPaint.plain(program);
        OutlineGeometryPaint.lit(program, false);
        OutlineGeometryPaint.mask(program, false);

        RenderSystem.disableCull();
        RenderSystem.setShader(() -> program);
    }

    private static void finish(ShaderInstance program)
    {
        OutlineGeometryPaint.noTexture(program);
        RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
    }

    /** @return the triangles of a part as a buffer, or {@code null} when it has none */
    private static RenderedBuffer build(Part part)
    {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();

        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.NEW_ENTITY);

        for (int i = 0; i < part.count(); i++)
        {
            /* Twice the side is added to the u: the own program reads the side from there */
            builder.vertex(part.drawn()[i * 3], part.drawn()[i * 3 + 1], part.drawn()[i * 3 + 2])
                .color(255, 255, 255, 255)
                .uv(part.uvs()[i * 2] + 2F * part.faceOf()[i], part.uvs()[i * 2 + 1])
                .overlayCoords(ShellHoles.overlayOf(part.holes(), i))
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(0F, 1F, 0F)
                .endVertex();
        }

        return builder.endOrDiscardIfEmpty();
    }

    private static void draw(ShaderInstance program, Part part)
    {
        RenderedBuffer built = build(part);

        if (built == null)
        {
            return;
        }

        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);

        try
        {
            buffer.bind();
            buffer.upload(built);
            ShellHoles.during(part.holes(), program, () -> submit(program, buffer, part.texture(), RenderSystem.getModelViewMatrix()));
        }
        finally
        {
            VertexBuffer.unbind();
            buffer.close();
        }
    }

    private static void submit(ShaderInstance program, VertexBuffer buffer, int texture, Matrix4f modelView)
    {
        OutlineGeometryPaint.noTexture(program);

        if (texture > 0)
        {
            /* The texels the body does not draw are not in the silhouette */
            OutlineGeometryPaint.clip(program);
            RenderSystem.setShaderTexture(0, texture);
        }
        else
        {
            RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
        }

        RenderSystem.setShader(() -> program);
        RenderSystem.colorMask(true, true, true, true);
        /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
        FramebufferEmission.afterDraw();

        /* Binding the program is what leaves the GL with a color mask of nothing under a shader pack (a hook of the pack, as the comment of OutlineBodyMask#drawing says),
         * so the mask is set after it: the draw is made by hand (the buffer, the uniforms, the bind, the mask, the elements) instead of by the game, which binds inside it */
        buffer.bind();
        initializeUniforms(program, modelView, RenderSystem.getProjectionMatrix());
        program.apply();
        GL11.glColorMask(true, true, true, true);
        /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
        FramebufferEmission.afterDraw();
        buffer.draw();
        program.clear();
        VertexBuffer.unbind();
    }

    private static void initializeUniforms(ShaderInstance program, Matrix4f modelView, Matrix4f projection)
    {
        for (int i = 0; i < 12; i++)
        {
            program.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        }

        if (program.MODEL_VIEW_MATRIX != null)
        {
            program.MODEL_VIEW_MATRIX.set(modelView);
        }

        if (program.PROJECTION_MATRIX != null)
        {
            program.PROJECTION_MATRIX.set(projection);
        }

        if (program.INVERSE_VIEW_ROTATION_MATRIX != null)
        {
            program.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        }

        if (program.COLOR_MODULATOR != null)
        {
            program.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        }

        if (program.TEXTURE_MATRIX != null)
        {
            program.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }

        if (program.GAME_TIME != null)
        {
            program.GAME_TIME.set(RenderSystem.getShaderGameTime());
        }

        if (program.SCREEN_SIZE != null)
        {
            Window window = Minecraft.getInstance().getWindow();

            program.SCREEN_SIZE.set((float) window.getWidth(), (float) window.getHeight());
        }
    }
}
