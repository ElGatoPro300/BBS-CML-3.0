package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.mob.MobPackColorPass;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Shared render pass utilities for vanilla-mesh forms (blocks and items) drawn through
 * {@link CustomVertexConsumerProvider} with UI previews, soft deferral, color passes, and picking.
 */
public final class VanillaMeshPass
{
    public static void renderUI(
        UIContext context,
        int x1,
        int y1,
        int x2,
        int y2,
        Form form,
        Color tint,
        Consumer<PoseStack> beforeNormalFix,
        BiConsumer<PoseStack, CustomVertexConsumerProvider> draw
    )
    {
        context.batcher.flush();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        PoseStack matrices = new PoseStack();
        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);
        float scale = form.uiScale.get();

        matrices.pushPose();

        try
        {
            MatrixStackUtils.multiply(matrices, uiMatrix);
            matrices.scale(scale, scale, scale);

            if (beforeNormalFix != null)
            {
                beforeNormalFix.accept(matrices);
            }

            matrices.last().normal().getScale(Vectors.EMPTY_3F);
            matrices.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            try (CustomVertexConsumerProvider.LayerScope layers = SoftOpacityPolicy.isSoft(tint.a) ? consumers.withLayerState(null, null, null, true) : null)
            {
                consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
                consumers.setUI(true);
                draw.accept(matrices, consumers);
                consumers.endBatch();
            }
        }
        finally
        {
            consumers.setUI(false);
            consumers.setSubstitute(null);
            matrices.popPose();
        }
    }

    public static void drawPicking(PoseStack stack, Color tint, int light, int overlay, Runnable setupPicker, MeshDraw draw)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        try (CustomVertexConsumerProvider.LayerScope layers = consumers.withLayerState(BBSShaders.pickerModelsPipeline, null, null, false))
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> setupPicker.run());
            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            draw.draw(stack, consumers, light, overlay);
            consumers.endBatch();
            consumers.setSubstitute(null);
        }
        finally
        {
            FramebufferEmission.afterDraw();
        }
    }

    /** Draws vanilla layers once with the program an effect chose ({@code null}: vanilla's own). */
    public static void drawLayers(
        PoseStack stack,
        Color color,
        int illumination,
        int overlay,
        GpuProgram effect,
        SoftDrawMode mode,
        Consumer<RenderType> pack,
        MeshDraw draw
    )
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        float gain = effect != null && FramebufferEmission.filling() ? MobPackColorPass.gainOf(color) : 1F;
        MobPackColorPass.applyGain(gain);
        RenderPipeline pipeline = effect != null
            ? Programs.pipeline(effect)
            : (mode == SoftDrawMode.NOSHADING ? BBSShaders.getModelCapturePipeline() : null);

        try (CustomVertexConsumerProvider.LayerScope layers = consumers.withLayerState(pipeline, null, null, SoftOpacityPolicy.isSoft(color.a)))
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                FramebufferEmission.coverOpacity(color.a);
                GlStateManager._enableBlend();

                if (mode.queued())
                {
                    /* The render layer sets its own state; a soft draw wants default blending, no leftover tint and depth on. */
                    GlStateManager._blendFuncSeparate(770, 771, 1, 0);
                    ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
                    GlStateManager._depthMask(true);
                }

                /* The effects of a pass of a shader pack go into the program the layer chose, after the state of the draw. */
                if (pack != null)
                {
                    pack.accept(layer);
                }
            });
            consumers.setSubstitute(BBSRendering.getColorConsumer(gain == 1F ? color : MobPackColorPass.unitOf(color, gain)));
            GlintLayers.fadedBy(color.a, () ->
            {
                draw.draw(stack, consumers, illumination, overlay);
                consumers.endBatch();
            });
            consumers.setSubstitute(null);
        }
        finally
        {
            if (gain != 1F)
            {
                ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
            }
            FramebufferEmission.afterDraw();
        }
    }

    private VanillaMeshPass()
    {}

    @FunctionalInterface
    public interface MeshDraw
    {
        void draw(PoseStack stack, CustomVertexConsumerProvider consumers, int light, int overlay);
    }
}
