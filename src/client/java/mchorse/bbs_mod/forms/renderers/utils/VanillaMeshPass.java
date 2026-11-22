package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;

/**
 * Shared render pass for vanilla-mesh forms (blocks, items) that draw through
 * {@link CustomVertexConsumerProvider} with color effects, picking, and soft deferral.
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
        Consumer<MatrixStack> beforeNormalFix,
        BiConsumer<MatrixStack, CustomVertexConsumerProvider> draw
    )
    {
        context.batcher.getContext().draw();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        MatrixStack matrices = context.batcher.getContext().getMatrices();
        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);
        float scale = form.uiScale.get();

        matrices.push();

        try
        {
            MatrixStackUtils.multiply(matrices, uiMatrix);
            matrices.scale(scale, scale, scale);

            FormColorDraw colors = new FormColorDraw(form.colorEffects.get(), matrices, false);

            if (beforeNormalFix != null)
            {
                beforeNormalFix.accept(matrices);
            }

            matrices.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            matrices.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            consumers.setUI(true);
            colors.run(() ->
            {
                draw.accept(matrices, consumers);
                consumers.draw();
            });
        }
        finally
        {
            consumers.setUI(false);
            consumers.setSubstitute(null);
            matrices.pop();
        }
    }

    public static void submit3D(
        FormRenderingContext context,
        Form form,
        Color formColor,
        Consumer<MatrixStack> preTransform,
        Function<MatrixStack, DoubleSupplier> distanceSupplier,
        Runnable setupPicker,
        MeshDraw draw
    )
    {
        boolean picking = context.isPicking();
        FormColorDraw colors = new FormColorDraw(form.colorEffects.get(), context.stack, picking);
        Color tint = new Color().set(context.color);
        int light = picking ? 0 : context.light;
        int overlay = OverlayTexture.DEFAULT_UV;

        tint.mul(formColor);

        context.stack.push();

        try
        {
            if (preTransform != null)
            {
                preTransform.accept(context.stack);
            }

            if (picking)
            {
                colors.run(() -> execute(context.stack, tint, light, overlay, setupPicker, SoftDrawMode.LIVE, draw));

                return;
            }

            MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);
            DoubleSupplier distance = distanceSupplier.apply(drawStack);

            /* With No shading the mesh is drawn after the shader pack composed the frame; a soft mesh is drawn
             * later, back to front, sorted by its reference point, like any other soft form. */
            if (SoftFlatDraw.tryDeferPostComposite(tint.a, form.noshadingOpacity.get(), context.ui, false, true, true, distance,
                () -> colors.run(() -> execute(drawStack, tint, light, overlay, null, SoftDrawMode.NOSHADING, draw))))
            {
                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance,
                () -> colors.run(() -> execute(drawStack, tint, light, overlay, null, SoftDrawMode.SOFT, draw))))
            {
                colors.run(() -> execute(context.stack, tint, light, overlay, null, SoftDrawMode.LIVE, draw));
            }
        }
        finally
        {
            context.stack.pop();
            RenderSystem.enableDepthTest();
        }
    }

    /**
     * @param setupPicker picker shader setup callback, or {@code null} when it is not a picking draw
     * @param mode        how the draw is made: a queued replay must not leave blend, colour or depth state to the
     *                    entry that follows it, and No shading draws with the BBS model shader
     */
    private static void execute(MatrixStack stack, Color tint, int light, int overlay, Runnable setupPicker, SoftDrawMode mode, MeshDraw draw)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        try
        {
            if (setupPicker != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    setupPicker.run();
                    RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
                });
            }
            else
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    RenderSystem.enableBlend();

                    if (mode.queued())
                    {
                        /* The render layer sets its own state; a soft draw wants default blending, no leftover tint and depth on. */
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                        RenderSystem.depthMask(true);
                    }

                    if (mode == SoftDrawMode.NOSHADING)
                    {
                        RenderSystem.setShader(BBSShaders::getModel);
                    }
                });
            }

            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            draw.draw(stack, consumers, light, overlay);
            consumers.draw();
        }
        finally
        {
            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }

    private VanillaMeshPass()
    {}

    @FunctionalInterface
    public interface MeshDraw
    {
        void draw(MatrixStack stack, CustomVertexConsumerProvider consumers, int light, int overlay);
    }
}
