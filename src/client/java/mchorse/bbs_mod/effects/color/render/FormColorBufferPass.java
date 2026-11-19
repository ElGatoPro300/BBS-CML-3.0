package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormatElement;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.List;

/** Uploads each affected buffer once so grading, emission and halo can replay the same geometry. */
public final class FormColorBufferPass
{
    public static void render(BufferBuilder.BuiltBuffer buffer, ColorEffects effects, MatrixStack root, boolean picking)
    {
        VertexFormat format = buffer.getParameters().format();

        if (picking || effects.isNeutral() || BBSRendering.isIrisShadowPass()
            || !format.getElements().contains(VertexFormats.TEXTURE_ELEMENT) || !GL11.glGetBoolean(GL11.GL_COLOR_WRITEMASK))
        {
            BufferRenderer.drawWithGlobalProgram(buffer);

            return;
        }

        try (RenderPassState state = new RenderPassState(); VertexBuffer vertices = new VertexBuffer(VertexBuffer.Usage.DYNAMIC))
        {
            try
            {
                /* Initialize the shared shaders before creating variants in their reload-owned cache. */
                ShaderProgram model = BBSShaders.getModel();
                vertices.bind();
                vertices.upload(buffer);
                int vertexBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
                ShaderProgram original = RenderSystem.getShader();
                ShaderProgram program = original;

                if (!BBSRendering.isIrisWorldShadersEnabled())
                {
                    program = FormUtilsClient.getProvider().getColorShaders().masked(original, format);
                }

                float[] modulation = RenderSystem.getShaderColor().clone();
                ShaderProgram selected = program;

                ModelSurfaceColorPass.render(effects, false, root, () -> selected, Color.white(), 0,
                    (shader, tint, light) ->
                    {
                        ShaderProgram drawProgram = shader.get();
                        RenderSystem.setShader(shader);
                        RenderSystem.setShaderColor(modulation[0] * tint.r, modulation[1] * tint.g,
                            modulation[2] * tint.b, modulation[3] * tint.a);

                        if (drawProgram.getUniform("NormalMat") != null)
                        {
                            drawProgram.getUniform("NormalMat").set(new Matrix3f());
                        }

                        vertices.bind();
                        VertexFormat expected = drawProgram == model || drawProgram == BBSShaders.getGlowCapture()
                            || drawProgram == BBSShaders.getSurfaceEmission(false) || drawProgram == BBSShaders.getSurfaceEmission(true)
                            ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : format;
                        List<Runnable> restore = new ArrayList<>();

                        try
                        {
                            attributes(vertexBuffer, format, expected, restore);
                            vertices.draw(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), drawProgram);
                        }
                        finally
                        {
                            restore.forEach(Runnable::run);
                            RenderSystem.setShaderColor(modulation[0], modulation[1], modulation[2], modulation[3]);
                        }
                    }, true);

            }
            finally
            {
                /* Iris tracks VertexBuffer.bind separately from GL; clear it before deleting this VAO. */
                VertexBuffer.unbind();
            }
        }
        finally
        {
            BufferRenderer.resetCurrentVertexBuffer();
        }
    }

    private static void attributes(int buffer, VertexFormat source, VertexFormat target, List<Runnable> restore)
    {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);

        for (int index = 0; index < target.getElements().size(); index++)
        {
            VertexFormatElement element = target.getElements().get(index);
            int sourceIndex = source.getElements().indexOf(element);

            if (sourceIndex >= 0)
            {
                int offset = 0;

                for (int i = 0; i < sourceIndex; i++)
                {
                    offset += source.getElements().get(i).getByteLength();
                }

                GL20.glEnableVertexAttribArray(index);
                element.setupState(index, offset, source.getVertexSizeByte());
            }
            else
            {
                GL20.glDisableVertexAttribArray(index);

                if (element == VertexFormats.OVERLAY_ELEMENT || element == VertexFormats.LIGHT_ELEMENT)
                {
                    int attribute = index;
                    int[] previous = new int[4];
                    GL30.glGetVertexAttribIiv(index, GL20.GL_CURRENT_VERTEX_ATTRIB, previous);
                    restore.add(() -> GL30.glVertexAttribI4iv(attribute, previous));
                    GL30.glVertexAttribI4i(index, 0, element == VertexFormats.OVERLAY_ELEMENT ? 10 : 0, 0, 1);
                }
                else
                {
                    int attribute = index;
                    float[] previous = new float[4];
                    GL20.glGetVertexAttribfv(index, GL20.GL_CURRENT_VERTEX_ATTRIB, previous);
                    restore.add(() -> GL20.glVertexAttrib4fv(attribute, previous));
                    GL20.glVertexAttrib4f(index, 1F, 1F, 1F, 1F);
                }
            }
        }
    }

    private FormColorBufferPass()
    {}
}
