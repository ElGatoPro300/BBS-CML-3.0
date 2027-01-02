package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.platform.MeshUniforms;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.platform.ShaderUniforms;
import mchorse.bbs_mod.platform.TextureBinds;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public class ModelVAORenderer
{
    public static void render(GpuProgram shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        render(shader, modelVAO, stack, r, g, b, a, light, overlay, -1);
    }

    /** @param piece the piece of the limb to draw, or -1 for all of it */
    public static void render(GpuProgram shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        draw(shader, modelVAO, stack, overlay, () ->
        {
            if (piece >= 0 && modelVAO instanceof ModelVAO limb)
            {
                limb.render(Programs.format(shader), r, g, b, a, light, overlay, piece);
            }
            else
            {
                modelVAO.render(Programs.format(shader), r, g, b, a, light, overlay);
            }
        });
    }

    /** Draws a run of vertices of a limb (see {@link ModelVAO#renderRange}) with the same state as {@link #render}. */
    public static void renderRange(GpuProgram shader, ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        draw(shader, limb, stack, overlay, () -> limb.renderRange(Programs.format(shader), r, g, b, a, light, overlay, first, count));
    }

    /** Draws all the pieces of a limb in some order (see {@link ModelVAO#renderOrdered}) with the same state as {@link #render}. */
    public static void renderOrdered(GpuProgram shader, ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        draw(shader, limb, stack, overlay, () -> limb.renderOrdered(Programs.format(shader), r, g, b, a, light, overlay, order));
    }

    private static void draw(GpuProgram shader, IModelVAO modelVAO, PoseStack stack, int overlay, Runnable arrays)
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
            shader.bbs$bind();

            /* The silhouette of the body: the program leaves the color mask at nothing once bound, and the mask would receive no color */
            if (OutlineBodyMask.drawing())
            {
                GL11.glColorMask(true, true, true, true);
            }

            arrays.run();
            TextureBinds.chosen();
            shader.bbs$unbind();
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

    public static void setupUniforms(PoseStack stack, GpuProgram shader)
    {
        FramebufferEmission.onProgram(shader);

        MeshUniforms.set(shader, new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.last().pose()));

        /* NormalMat is present by default in Iris' shaders, but when there is no Iris,
         * the BBS mod's model.json shader is being used instead that provides NormalMat
         * uniform.
         */
        GpuUniform normalUniform = GpuUniform.of(shader, "NormalMat");

        if (normalUniform != null)
        {
            normalUniform.set(stack.last().normal());
        }

        GpuUniform viewRotationUniform = ShaderUniforms.viewRotation(shader);

        if (viewRotationUniform != null)
        {
            viewRotationUniform.set(InverseView.get());
        }

        MeshUniforms.setLook(shader);

        GpuUniform unlit = GpuUniform.of(shader, "Unlit");

        if (unlit != null)
        {
            unlit.set(BBSRendering.isFramebufferContentUnlit() ? 1F : 0F);
        }
    }
}
