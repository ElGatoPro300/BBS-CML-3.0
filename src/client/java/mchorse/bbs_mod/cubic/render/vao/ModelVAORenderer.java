package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.graphics.InverseView;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public class ModelVAORenderer
{
    public static void render(ShaderProgram shader, IModelVAO modelVAO, MatrixStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        render(shader, modelVAO, stack, r, g, b, a, light, overlay, -1);
    }

    /** @param piece the piece of the limb to draw, or -1 for all of it */
    public static void render(ShaderProgram shader, IModelVAO modelVAO, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int currentElementArrayBuffer = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);

        setupUniforms(stack, shader);

        shader.bind();

        /* The silhouette of the body: the program leaves the color mask at nothing once bound, and the mask would receive no color */
        if (OutlineBodyMask.drawing())
        {
            GL11.glColorMask(true, true, true, true);
        }

        if (piece >= 0 && modelVAO instanceof ModelVAO limb)
        {
            limb.render(shader.getFormat(), r, g, b, a, light, overlay, piece);
        }
        else
        {
            modelVAO.render(shader.getFormat(), r, g, b, a, light, overlay);
        }
        shader.unbind();
        FramebufferEmission.afterDraw();

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    /** Draws a run of vertices of a limb (see {@link ModelVAO#renderRange}) with the same state as {@link #render}. */
    public static void renderRange(ShaderProgram shader, ModelVAO limb, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int currentElementArrayBuffer = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);

        setupUniforms(stack, shader);

        shader.bind();

        /* The silhouette of the body: the program leaves the color mask at nothing once bound, and the mask would receive no color */
        if (OutlineBodyMask.drawing())
        {
            GL11.glColorMask(true, true, true, true);
        }

        limb.renderRange(shader.getFormat(), r, g, b, a, light, overlay, first, count);
        shader.unbind();
        FramebufferEmission.afterDraw();

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    /** Draws all the pieces of a limb in some order (see {@link ModelVAO#renderOrdered}) with the same state as {@link #render}. */
    public static void renderOrdered(ShaderProgram shader, ModelVAO limb, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int currentElementArrayBuffer = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);

        setupUniforms(stack, shader);

        shader.bind();

        /* The silhouette of the body: the program leaves the color mask at nothing once bound, and the mask would receive no color */
        if (OutlineBodyMask.drawing())
        {
            GL11.glColorMask(true, true, true, true);
        }

        limb.renderOrdered(shader.getFormat(), r, g, b, a, light, overlay, order);
        shader.unbind();
        FramebufferEmission.afterDraw();

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    public static void setupUniforms(MatrixStack stack, ShaderProgram shader)
    {
        FramebufferEmission.onProgram(shader);

        for (int i = 0; i < 12; i++)
        {
            shader.addSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        }

        if (shader.projectionMat != null)
        {
            shader.projectionMat.set(RenderSystem.getProjectionMatrix());
        }

        if (shader.modelViewMat != null)
        {
            shader.modelViewMat.set(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix()));
        }

        /* NormalMat is present by default in Iris' shaders, but when there is no Iris,
         * the BBS mod's model.json shader is being used instead that provides NormalMat
         * uniform.
         */
        GlUniform normalUniform = shader.getUniform("NormalMat");

        if (normalUniform != null)
        {
            normalUniform.set(stack.peek().getNormalMatrix());
        }

        GlUniform viewRotationUniform = shader.getUniform("ViewRotationMat");

        if (viewRotationUniform != null)
        {
            viewRotationUniform.set(InverseView.get());
        }

        if (shader.fogStart != null)
        {
            shader.fogStart.set(RenderSystem.getShaderFogStart());
        }

        if (shader.fogEnd != null)
        {
            shader.fogEnd.set(RenderSystem.getShaderFogEnd());
        }

        if (shader.fogColor != null)
        {
            shader.fogColor.set(RenderSystem.getShaderFogColor());
        }

        if (shader.fogShape != null)
        {
            shader.fogShape.set(RenderSystem.getShaderFogShape().getId());
        }

        if (shader.colorModulator != null)
        {
            shader.colorModulator.set(1F, 1F, 1F, 1F);
        }

        /* The glint takes its strength and its tint from the state of the render system, as in a vanilla draw */
        if (shader.glintAlpha != null)
        {
            shader.glintAlpha.set(RenderSystem.getShaderGlintAlpha());

            if (shader.colorModulator != null)
            {
                shader.colorModulator.set(RenderSystem.getShaderColor());
            }
        }

        if (shader.gameTime != null)
        {
            shader.gameTime.set(RenderSystem.getShaderGameTime());
        }

        if (shader.textureMat != null)
        {
            shader.textureMat.set(RenderSystem.getTextureMatrix());
        }

        RenderSystem.setupShaderLights(shader);

        GlUniform unlit = shader.getUniform("Unlit");

        if (unlit != null)
        {
            unlit.set(BBSRendering.isFramebufferContentUnlit() ? 1F : 0F);
        }
    }
}
