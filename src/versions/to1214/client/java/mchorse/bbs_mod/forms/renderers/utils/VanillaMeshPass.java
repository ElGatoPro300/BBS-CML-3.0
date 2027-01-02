package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.mob.MobPackColorPass;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;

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
        context.batcher.getContext().flush();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        PoseStack matrices = GuiMatrices.space(context.batcher.getContext());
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

            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            consumers.setUI(true);
            draw.accept(matrices, consumers);
            consumers.endBatch();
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

        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            setupPicker.run();
            Programs.use(BBSPrograms::getPickerModelsProgram);
        });
        consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
        draw.draw(stack, consumers, light, overlay);
        consumers.endBatch();
        consumers.setSubstitute(null);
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

        /* A glow inside a framebuffer form: its brightness past 1 does not fit in the color of a vertex (a byte a channel), so the vertices carry the unit color and the program multiplies the gain back */
        float effectGain = effect != null && FramebufferEmission.filling() ? MobPackColorPass.gainOf(color) : 1F;

        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            /* The glint of an enchanted item is light added over it: with the default blending, or the program of the model, it was an opaque stain */
            boolean glint = effect == null && GlintLayers.isVanillaGlint(layer);

            GlState.enableBlend();

            if (mode.queued() && !glint)
            {
                /* The render layer sets its own state; a soft draw wants default blending, no leftover tint and depth on. */
                GlState.defaultBlendFunc();
                DrawLook.setColor(1F, 1F, 1F, 1F);
                GlState.depthMask(true);
            }

            if (mode == SoftDrawMode.NOSHADING && !glint)
            {
                Programs.use(BBSPrograms::getModel);
                /* The last model that was drawn left its normal matrix in the program */
                FramebufferEmission.prepareMeshProgram(BBSPrograms.getModel());
            }

            if (effect != null)
            {
                Programs.use(effect);

                /* A framebuffer form being filled (with or without a pack): the effect writes or darkens its second attachment and keeps the alpha of the buffer (see FramebufferEmission). The layer set its
                 * own blend when it started: the darkening of a negative glow is set again */
                FramebufferEmission.onProgram(effect);
                MobPackColorPass.applyGain(effectGain);

                if (effect == BBSPrograms.getSurfaceEmission(true))
                {
                    GlState.blendFunc(GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GlState.depthMask(false);
                    DepthConvention.depthCloserOrEqual();
                }
            }
            else if (mode != SoftDrawMode.NOSHADING && FramebufferEmission.filling() && FramebufferEmission.claimTexture(DrawLook.getTexture(0)))
            {
                /* A framebuffer form being filled, and the atlas has PBR: the program of the model, which writes the attachments (see FramebufferEmission) */
                Programs.use(BBSPrograms::getModel);
                FramebufferEmission.prepareMeshProgram(BBSPrograms.getModel());
                FramebufferEmission.onProgram(BBSPrograms.getModel());
            }
            else if (FramebufferEmission.filling() && mode != SoftDrawMode.NOSHADING && Programs.current() != null)
            {
                /* A layer with another program covers the emission drawn under it (see FramebufferEmission) */
                FramebufferEmission.coverOpacity(color.a);
                FramebufferEmission.onProgram(Programs.current());
            }

            /* The effects of a pass of a shader pack go into the program the layer chose, after the state of the draw. */
            if (pack != null)
            {
                pack.accept(layer);
            }
        });
        consumers.setSubstitute(BBSRendering.getColorConsumer(effectGain == 1F ? color : MobPackColorPass.unitOf(color, effectGain)));
        GlintLayers.fadedBy(color.a, () ->
        {
            draw.draw(stack, consumers, illumination, overlay);
            consumers.endBatch();
        });
        consumers.setSubstitute(null);

        if (effectGain != 1F)
        {
            DrawLook.setColor(1F, 1F, 1F, 1F);
        }

        /* Gives the alpha of the buffer back (a color effect closes it), with or without a second attachment */
        FramebufferEmission.afterDraw();
    }

    private VanillaMeshPass()
    {}

    @FunctionalInterface
    public interface MeshDraw
    {
        void draw(PoseStack stack, CustomVertexConsumerProvider consumers, int light, int overlay);
    }
}
