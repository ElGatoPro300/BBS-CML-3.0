package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

public class ModelVAORenderer
{
    public static void render(GlProgram shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        render(shader, modelVAO, stack, r, g, b, a, light, overlay, -1);
    }

    /** @param piece the limb piece to draw, or -1 for the entire mesh */
    public static void render(GlProgram shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        if (shader == null || shader.getProgramId() <= 0 || modelVAO == null)
        {
            return;
        }
        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose())))
        {
            setupUniforms(stack, shader);
            if (piece >= 0 && modelVAO instanceof ModelVAO limb)
            {
                limb.render(DefaultVertexFormat.ENTITY, r, g, b, a, light, overlay, piece);
            }
            else
            {
                modelVAO.render(DefaultVertexFormat.ENTITY, r, g, b, a, light, overlay);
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

    /** Sets the per-part uniforms and binds the BBS blocks; call right before drawing. */
    public static void setupUniforms(PoseStack stack, GlProgram shader)
    {
        if (shader == null)
        {
            return;
        }

        BBSUniforms.MODEL.set("NormalMat", stack.last().normal());
        BBSUniforms.bind(shader);

        /* Shader pack programs keep loose engine uniforms; pipeline programs read them from engine blocks. */
        if (!ProgramBindings.get(shader).hasSourceNames())
        {
            return;
        }

        int id = shader.getProgramId();
        int normalMat = GL20.glGetUniformLocation(id, "NormalMat");
        int modelViewMat = GL20.glGetUniformLocation(id, "ModelViewMat");
        int projMat = GL20.glGetUniformLocation(id, "ProjMat");
        int colorModulator = GL20.glGetUniformLocation(id, "ColorModulator");

        try (MemoryStack memory = MemoryStack.stackPush())
        {
            if (normalMat >= 0)
            {
                GL20.glUniformMatrix3fv(normalMat, false, stack.last().normal().get(memory.mallocFloat(9)));
            }

            if (modelViewMat >= 0)
            {
                Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose());

                GL20.glUniformMatrix4fv(modelViewMat, false, modelView.get(memory.mallocFloat(16)));
            }

            if (projMat >= 0)
            {
                GL20.glUniformMatrix4fv(projMat, false, BBSRendering.getProjectionMatrix().get(memory.mallocFloat(16)));
            }
        }

        if (colorModulator >= 0)
        {
            GL20.glUniform4f(colorModulator, 1F, 1F, 1F, 1F);
        }
    }
}
