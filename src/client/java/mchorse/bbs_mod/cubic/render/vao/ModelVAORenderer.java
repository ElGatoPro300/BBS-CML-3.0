package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.graphics.InverseView;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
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
        VertexFormat format = BBSShaders.formatOf(shader);

        setupUniforms(stack, shader);

        shader.bind();

        /* The silhouette of the body: the program leaves the color mask at nothing once bound, and the mask would receive no color */
        if (OutlineBodyMask.drawing())
        {
            GL11.glColorMask(true, true, true, true);
        }

        if (piece >= 0 && modelVAO instanceof ModelVAO limb)
        {
            limb.render(format, r, g, b, a, light, overlay, piece);
        }
        else
        {
            modelVAO.render(format, r, g, b, a, light, overlay);
        }
        bindTexture();
        shader.unbind();
        FramebufferEmission.afterDraw();

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    /** Synchronizes texture unit zero with the material selected for this draw on 1.21.4. */
    public static void bindTexture()
    {
        GlStateManager._activeTexture(GL30.GL_TEXTURE0);
        GlStateManager._bindTexture(RenderSystem.getShaderTexture(0));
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

        limb.renderRange(BBSShaders.formatOf(shader), r, g, b, a, light, overlay, first, count);
        bindTexture();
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

        limb.renderOrdered(BBSShaders.formatOf(shader), r, g, b, a, light, overlay, order);
        shader.unbind();
        FramebufferEmission.afterDraw();

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    public static void setupUniforms(MatrixStack stack, ShaderProgram shader)
    {
        FramebufferEmission.onProgram(shader);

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

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());

        shader.initializeUniforms(VertexFormat.DrawMode.TRIANGLES, modelView, RenderSystem.getProjectionMatrix(), MinecraftClient.getInstance().getWindow());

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
