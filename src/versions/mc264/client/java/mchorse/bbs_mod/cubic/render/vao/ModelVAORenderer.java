package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.PlacedLayer;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

public class ModelVAORenderer
{
    public static void render(GpuProgram shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay)
    {
        render(shader, modelVAO, stack, r, g, b, a, light, overlay, -1);
    }

    /** @param piece the limb piece to draw, or -1 for the entire mesh */
    public static void render(GpuProgram shader, IModelVAO modelVAO, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        draw(shader, modelVAO, stack, overlay, () ->
        {
            if (piece >= 0 && modelVAO instanceof ModelVAO limb)
            {
                limb.render(DefaultVertexFormat.ENTITY, r, g, b, a, light, overlay, piece);
            }
            else
            {
                modelVAO.render(DefaultVertexFormat.ENTITY, r, g, b, a, light, overlay);
            }
        });
    }

    public static boolean isEntityPipeline(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return false;
        }

        VertexFormat format = pipeline.getVertexFormat();

        return format == DefaultVertexFormat.ENTITY
            || (BBSRendering.isIrisLoaded() && IrisFormPipelines.isEntityFormat(format));
    }

    public static RenderPipeline resolveEntityPipeline(RenderPipeline shader)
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
    public static void renderRange(GpuProgram shader, ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        draw(shader, limb, stack, overlay, () -> limb.renderRange(DefaultVertexFormat.ENTITY, r, g, b, a, light, overlay, first, count));
    }

    /** Draws all the pieces of a limb in some order (see {@link ModelVAO#renderOrdered}) with the same state as {@link #render}. */
    public static void renderOrdered(GpuProgram shader, ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        draw(shader, limb, stack, overlay, () -> limb.renderOrdered(DefaultVertexFormat.ENTITY, r, g, b, a, light, overlay, order));
    }

    private static void draw(RenderPipeline shader, IModelVAO modelVAO, PoseStack stack, int overlay, Runnable arrays)
    {
        if (modelVAO == null)
        {
            return;
        }

        Holes holes = modelVAO instanceof ModelVAO limb ? limb.getHoles() : null;
        RenderPipeline resolved = resolveEntityPipeline(shader);
        RenderPipeline pipeline = holes == null ? resolved : PlacedLayer.withRoom(resolved);

        try (ShaderDrawScope scope = new ShaderDrawScope(pipeline, new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose())))
        {
            setupUniforms(stack);

            if (holes != null)
            {
                holes.begin(pipeline, overlay);
            }


            try
            {
                arrays.run();
            }
            finally
            {
                if (holes != null)
                {
                    holes.finish();
                }
            }
        }
    }

    /** Sets the per-part uniforms; call right before drawing. */
    /** All the programs read the same ones. */
    public static void setupUniforms(PoseStack stack, GpuProgram program)
    {
        setupUniforms(stack);
    }

    public static void setupUniforms(PoseStack stack)
    {
        BBSUniforms.MODEL.set("NormalMat", stack.last().normal());
        BBSUniforms.MODEL.set("ViewRotationMat", InverseView.get());
        BBSUniforms.MODEL.set("Unlit", BBSRendering.isFramebufferContentUnlit() ? 1F : 0F);
    }
}
