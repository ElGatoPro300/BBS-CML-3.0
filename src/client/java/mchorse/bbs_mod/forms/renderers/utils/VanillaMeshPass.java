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
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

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

            if (beforeNormalFix != null)
            {
                beforeNormalFix.accept(matrices);
            }

            matrices.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            matrices.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            consumers.setUI(true);
            draw.accept(matrices, consumers);
            consumers.draw();
        }
        finally
        {
            consumers.setUI(false);
            consumers.setSubstitute(null);
            matrices.pop();
        }
    }

    public static void drawPicking(MatrixStack stack, Color tint, int light, int overlay, Runnable setupPicker, MeshDraw draw)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
        {
            setupPicker.run();
            RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
        });
        consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
        draw.draw(stack, consumers, light, overlay);
        consumers.draw();
        consumers.setSubstitute(null);
    }

    /** Draws vanilla layers once with the program an effect chose ({@code null}: vanilla's own). */
    public static void drawLayers(
        MatrixStack stack,
        Color color,
        int illumination,
        int overlay,
        ShaderProgram effect,
        SoftDrawMode mode,
        Consumer<RenderLayer> pack,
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

            RenderSystem.enableBlend();

            if (mode.queued() && !glint)
            {
                /* The render layer sets its own state; a soft draw wants default blending, no leftover tint and depth on. */
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                RenderSystem.depthMask(true);
            }

            if (mode == SoftDrawMode.NOSHADING && !glint)
            {
                RenderSystem.setShader(BBSShaders::getModel);
                /* The last model that was drawn left its normal matrix in the program */
                FramebufferEmission.prepareMeshProgram(BBSShaders.getModel());
            }

            if (effect != null)
            {
                RenderSystem.setShader(() -> effect);

                /* A framebuffer form being filled (with or without a pack): the effect writes or darkens its second attachment and keeps the alpha of the buffer (see FramebufferEmission). The layer set its
                 * own blend when it started: the darkening of a negative glow is set again */
                FramebufferEmission.onProgram(effect);
                MobPackColorPass.applyGain(effectGain);

                if (effect == BBSShaders.getSurfaceEmission(true))
                {
                    RenderSystem.blendFunc(GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    RenderSystem.depthMask(false);
                    RenderSystem.depthFunc(GL11.GL_LEQUAL);
                }
            }
            else if (mode != SoftDrawMode.NOSHADING && FramebufferEmission.filling() && FramebufferEmission.claimTexture(RenderSystem.getShaderTexture(0)))
            {
                /* A framebuffer form being filled, and the atlas has PBR: the program of the model, which writes the attachments (see FramebufferEmission) */
                RenderSystem.setShader(BBSShaders::getModel);
                FramebufferEmission.prepareMeshProgram(BBSShaders.getModel());
                FramebufferEmission.onProgram(BBSShaders.getModel());
            }
            else if (FramebufferEmission.filling() && mode != SoftDrawMode.NOSHADING && RenderSystem.getShader() != null)
            {
                /* A layer with another program covers the emission drawn under it (see FramebufferEmission) */
                FramebufferEmission.coverOpacity(color.a);
                FramebufferEmission.onProgram(RenderSystem.getShader());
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
            consumers.draw();
        });
        consumers.setSubstitute(null);

        if (effectGain != 1F)
        {
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }

        /* Gives the alpha of the buffer back (a color effect closes it), with or without a second attachment */
        FramebufferEmission.afterDraw();
    }

    private VanillaMeshPass()
    {}

    @FunctionalInterface
    public interface MeshDraw
    {
        void draw(MatrixStack stack, CustomVertexConsumerProvider consumers, int light, int overlay);
    }
}
