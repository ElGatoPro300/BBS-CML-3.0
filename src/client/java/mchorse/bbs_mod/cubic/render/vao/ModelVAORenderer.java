package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlProgram;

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
        if (modelVAO == null || (GlState.isOpenGl() && (shader == null || shader.getProgramId() <= 0)))
        {
            return;
        }

        RenderPipeline pipeline = resolveEntityPipeline(shader);

        if (!GlState.isOpenGl())
        {
            BBSShaders.recordPipeline(pipeline);
        }

        VertexFormat format = DefaultVertexFormat.ENTITY;

        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose())))
        {
            setupUniforms(stack, shader);

            if (OutlineBodyMask.drawing())
            {
                GlState._colorMask(15);
            }

            if (piece >= 0 && modelVAO instanceof ModelVAO limb)
            {
                limb.render(format, r, g, b, a, light, overlay, piece);
            }
            else
            {
                modelVAO.render(format, r, g, b, a, light, overlay);
            }
        }
    }

    public static boolean isEntityPipeline(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return false;
        }

        VertexFormat format = pipeline.getVertexFormatBinding(0);

        return format == DefaultVertexFormat.ENTITY
            || (BBSRendering.isIrisLoaded() && IrisFormPipelines.isEntityFormat(format));
    }

    public static RenderPipeline resolveEntityPipeline(GlProgram shader)
    {
        RenderPipeline pipeline = BBSShaders.pipelineOf(shader);

        if (!isEntityPipeline(pipeline))
        {
            pipeline = ShaderDrawScope.getCurrentPipeline();
        }

        if (!isEntityPipeline(pipeline))
        {
            pipeline = BBSShaders.modelPipeline;
        }

        return BBSRendering.resolveImmediatePipeline(pipeline);
    }

    public static int getTexture()
    {
        return ShaderDrawScope.getShaderTexture(0);
    }

    public static void bindTexture(int texture)
    {
        ShaderDrawScope.setShaderTexture(0, texture);
    }

    /** Draws a run of vertices of a limb (see {@link ModelVAO#renderRange}) with the same state as {@link #render}. */
    public static void renderRange(GlProgram shader, ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        if (limb == null || (GlState.isOpenGl() && (shader == null || shader.getProgramId() <= 0)))
        {
            return;
        }

        RenderPipeline pipeline = resolveEntityPipeline(shader);

        if (!GlState.isOpenGl())
        {
            BBSShaders.recordPipeline(pipeline);
        }

        VertexFormat format = DefaultVertexFormat.ENTITY;

        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose())))
        {
            setupUniforms(stack, shader);

            if (OutlineBodyMask.drawing())
            {
                GlState._colorMask(15);
            }

            limb.renderRange(format, r, g, b, a, light, overlay, first, count);
        }
    }

    /** Sets the per-part uniforms and binds the BBS blocks; call right before drawing. */
    public static void setupUniforms(PoseStack stack, GlProgram shader)
    {
        BBSUniforms.MODEL.set("NormalMat", stack.last().normal());
        BBSUniforms.MODEL.set("ViewRotationMat", InverseView.get());
        BBSUniforms.MODEL.set("Unlit", BBSRendering.isFramebufferContentUnlit() ? 1F : 0F);

        if (!GlState.isOpenGl() || shader == null)
        {
            return;
        }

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

        int viewRotation = GL20.glGetUniformLocation(shader.getProgramId(), "ViewRotationMat");

        if (viewRotation >= 0)
        {
            try (MemoryStack memory = MemoryStack.stackPush())
            {
                GL20.glUniformMatrix3fv(viewRotation, false, InverseView.get().get(memory.mallocFloat(9)));
            }
        }

        int unlit = GL20.glGetUniformLocation(shader.getProgramId(), "Unlit");

        if (unlit >= 0)
        {
            GL20.glUniform1f(unlit, BBSRendering.isFramebufferContentUnlit() ? 1F : 0F);
        }
    }
}
