package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.platform.ShaderUniforms;

import net.minecraft.client.renderer.ShaderInstance;

import org.joml.Matrix4f;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public class ModelVAORenderer
{
    public static void render(ShaderInstance shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        render(shader, modelVAO, stack, r, g, b, a, light, overlay, -1);
    }

    /** @param piece the piece of the limb to draw, or -1 for all of it */
    public static void render(ShaderInstance shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        draw(shader, modelVAO, stack, overlay, () ->
        {
            if (piece >= 0 && modelVAO instanceof ModelVAO limb)
            {
                limb.render(shader.getVertexFormat(), r, g, b, a, light, overlay, piece);
            }
            else
            {
                modelVAO.render(shader.getVertexFormat(), r, g, b, a, light, overlay);
            }
        });
    }

    /** Draws a run of vertices of a limb (see {@link ModelVAO#renderRange}) with the same state as {@link #render}. */
    public static void renderRange(ShaderInstance shader, ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        draw(shader, limb, stack, overlay, () -> limb.renderRange(shader.getVertexFormat(), r, g, b, a, light, overlay, first, count));
    }

    /** Draws all the pieces of a limb in some order (see {@link ModelVAO#renderOrdered}) with the same state as {@link #render}. */
    public static void renderOrdered(ShaderInstance shader, ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        draw(shader, limb, stack, overlay, () -> limb.renderOrdered(shader.getVertexFormat(), r, g, b, a, light, overlay, order));
    }

    private static void draw(ShaderInstance shader, IModelVAO modelVAO, PoseStack stack, int overlay, Runnable arrays)
    {
        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int currentElementArrayBuffer = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        Holes holes = modelVAO instanceof ModelVAO limb ? limb.getHoles() : null;

        setupUniforms(stack, shader);

        if (holes != null)
        {
            holes.begin(shader, overlay);
        }

        try
        {
            shader.apply();

            /* The silhouette of the body: the program leaves the color mask at nothing once bound, and the mask would receive no color */
            if (OutlineBodyMask.drawing())
            {
                GL11.glColorMask(true, true, true, true);
            }

            arrays.run();
            shader.clear();
            FramebufferEmission.afterDraw();
        }
        finally
        {
            if (holes != null)
            {
                holes.finish();
            }
        }

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    public static void setupUniforms(PoseStack stack, ShaderInstance shader)
    {
        FramebufferEmission.onProgram(shader);

        for (int i = 0; i < 12; i++)
        {
            shader.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        }

        if (shader.PROJECTION_MATRIX != null)
        {
            shader.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
        }

        if (shader.MODEL_VIEW_MATRIX != null)
        {
            shader.MODEL_VIEW_MATRIX.set(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.last().pose()));
        }

        /* NormalMat is present by default in Iris' shaders, but when there is no Iris,
         * the BBS mod's model.json shader is being used instead that provides NormalMat
         * uniform.
         */
        Uniform normalUniform = shader.getUniform("NormalMat");

        if (normalUniform != null)
        {
            normalUniform.set(stack.last().normal());
        }

        Uniform viewRotationUniform = ShaderUniforms.viewRotation(shader);

        if (viewRotationUniform != null)
        {
            viewRotationUniform.set(InverseView.get());
        }

        if (shader.FOG_START != null)
        {
            shader.FOG_START.set(RenderSystem.getShaderFogStart());
        }

        if (shader.FOG_END != null)
        {
            shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        }

        if (shader.FOG_COLOR != null)
        {
            shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        }

        if (shader.FOG_SHAPE != null)
        {
            shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        }

        if (shader.COLOR_MODULATOR != null)
        {
            shader.COLOR_MODULATOR.setMat2x2(1F, 1F, 1F, 1F);
        }

        /* The glint takes its strength and its tint from the state of the render system, as in a vanilla draw */
        if (shader.GLINT_ALPHA != null)
        {
            shader.GLINT_ALPHA.set(RenderSystem.getShaderGlintAlpha());

            if (shader.COLOR_MODULATOR != null)
            {
                shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
            }
        }

        if (shader.GAME_TIME != null)
        {
            shader.GAME_TIME.set(RenderSystem.getShaderGameTime());
        }

        if (shader.TEXTURE_MATRIX != null)
        {
            shader.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }

        RenderSystem.setupShaderLights(shader);

        Uniform unlit = shader.getUniform("Unlit");

        if (unlit != null)
        {
            unlit.set(BBSRendering.isFramebufferContentUnlit() ? 1F : 0F);
        }
    }
}
