package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.UniformLocations;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

public class ModelVAORenderer
{
    public static void render(ShaderProgram shader, IModelVAO modelVAO, MatrixStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        render(shader, modelVAO, stack, r, g, b, a, light, overlay, -1);
    }

    /** @param piece the limb piece to draw, or -1 for the entire mesh */
    public static void render(ShaderProgram shader, IModelVAO modelVAO, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        if (shader == null || shader == ShaderProgram.INVALID || modelVAO == null)
        {
            return;
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix())))
        {
            setupUniforms(stack, shader);

            if (OutlineBodyMask.drawing())
            {
                GL11.glColorMask(true, true, true, true);
            }

            if (piece >= 0 && modelVAO instanceof ModelVAO limb)
            {
                limb.render(BBSShaders.pipelineOf(shader).getVertexFormat(), r, g, b, a, light, overlay, piece);
            }
            else
            {
                modelVAO.render(BBSShaders.pipelineOf(shader).getVertexFormat(), r, g, b, a, light, overlay);
            }
        }
    }

    public static int getTexture()
    {
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._activeTexture(active);
        return texture;
    }

    public static void bindTexture(int texture)
    {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture);
    }

    /** Draws a run of vertices of a limb (see {@link ModelVAO#renderRange}) with the same state as {@link #render}. */
    public static void renderRange(ShaderProgram shader, ModelVAO limb, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        if (shader == null || shader == ShaderProgram.INVALID || limb == null)
        {
            return;
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix())))
        {
            setupUniforms(stack, shader);

            if (OutlineBodyMask.drawing())
            {
                GL11.glColorMask(true, true, true, true);
            }

            limb.renderRange(BBSShaders.pipelineOf(shader).getVertexFormat(), r, g, b, a, light, overlay, first, count);
        }
    }

    /** Draws all the pieces of a limb in some order (see {@link ModelVAO#renderOrdered}) with the same state as {@link #render}. */
    public static void renderOrdered(ShaderProgram shader, ModelVAO limb, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        if (shader == null || shader == ShaderProgram.INVALID || limb == null)
        {
            return;
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix())))
        {
            setupUniforms(stack, shader);

            /* The silhouette of the body: the program leaves the color mask at nothing once bound, and the mask would receive no color */
            if (OutlineBodyMask.drawing())
            {
                GL11.glColorMask(true, true, true, true);
            }

            limb.renderOrdered(BBSShaders.pipelineOf(shader).getVertexFormat(), r, g, b, a, light, overlay, order);
        }
    }

    public static void setupUniforms(MatrixStack stack, ShaderProgram shader)
    {
        if (shader == null)
        {
            return;
        }

        UniformLocations locations = UniformLocations.get(shader);

        try (MemoryStack memory = MemoryStack.stackPush())
        {
            if (locations.normalMat >= 0)
            {
                GL20.glUniformMatrix3fv(locations.normalMat, false, stack.peek().getNormalMatrix().get(memory.mallocFloat(9)));
            }

            if (locations.modelViewMat >= 0)
            {
                Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());

                GL20.glUniformMatrix4fv(locations.modelViewMat, false, modelView.get(memory.mallocFloat(16)));
            }

            if (locations.projMat >= 0)
            {
                GL20.glUniformMatrix4fv(locations.projMat, false, BBSRendering.getProjectionMatrix().get(memory.mallocFloat(16)));
            }
        }

        if (locations.colorModulator >= 0)
        {
            GL20.glUniform4f(locations.colorModulator, 1F, 1F, 1F, 1F);
        }

        int viewRotation = GL20.glGetUniformLocation(shader.getGlRef(), "ViewRotationMat");

        if (viewRotation >= 0)
        {
            try (MemoryStack memory = MemoryStack.stackPush())
            {
                GL20.glUniformMatrix3fv(viewRotation, false, InverseView.get().get(memory.mallocFloat(9)));
            }
        }

        int unlit = GL20.glGetUniformLocation(shader.getGlRef(), "Unlit");

        if (unlit >= 0)
        {
            GL20.glUniform1f(unlit, BBSRendering.isFramebufferContentUnlit() ? 1F : 0F);
        }
    }
}
