package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.InverseView;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public class ModelVAORenderer
{
    public static void render(ShaderProgram shader, IModelVAO modelVAO, MatrixStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int currentElementArrayBuffer = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);

        GlStateManager._glUseProgram(shader.getGlRef());
        setupUniforms(stack, shader);

        modelVAO.render(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, r, g, b, a, light, overlay);

        GlStateManager._activeTexture(GL30.GL_TEXTURE0);
        GlStateManager._bindTexture(GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D));

        GlStateManager._glUseProgram(0);

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    public static void setupUniforms(MatrixStack stack, ShaderProgram shader)
    {
        if (shader == null)
        {
            return;
        }

        int glRef = shader.getGlRef();

        int normalLoc = GL20.glGetUniformLocation(glRef, "NormalMat");

        if (normalLoc >= 0)
        {
            float[] buffer = new float[9];

            stack.peek().getNormalMatrix().get(buffer);
            GL30.glUniformMatrix3fv(normalLoc, false, buffer);
        }

        int viewRotLoc = GL20.glGetUniformLocation(glRef, "ViewRotationMat");

        if (viewRotLoc >= 0)
        {
            float[] buffer = new float[9];

            InverseView.get().get(buffer);
            GL30.glUniformMatrix3fv(viewRotLoc, false, buffer);
        }

        int modelViewLoc = GL20.glGetUniformLocation(glRef, "ModelViewMat");

        if (modelViewLoc >= 0)
        {
            Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
            float[] buffer = new float[16];

            modelView.get(buffer);
            GL20.glUniformMatrix4fv(modelViewLoc, false, buffer);
        }

        int projLoc = GL20.glGetUniformLocation(glRef, "ProjMat");

        if (projLoc >= 0)
        {
            float[] buffer = new float[16];

            BBSRendering.getProjectionMatrix().get(buffer);
            GL20.glUniformMatrix4fv(projLoc, false, buffer);
        }

        int colorModLoc = GL20.glGetUniformLocation(glRef, "ColorModulator");

        if (colorModLoc >= 0)
        {
            GL20.glUniform4f(colorModLoc, 1F, 1F, 1F, 1F);
        }
    }
}
