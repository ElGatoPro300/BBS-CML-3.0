package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

public class BlockFormRenderer extends FormRenderer<BlockForm>
{
    public BlockFormRenderer(BlockForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.getContext().draw();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        MatrixStack matrices = context.batcher.getContext().getMatrices();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        matrices.push();
        MatrixStackUtils.multiply(matrices, uiMatrix);
        matrices.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());
        matrices.translate(-0.5F, 0F, -0.5F);

        matrices.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
        matrices.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Color set = this.form.color.get();

        consumers.setSubstitute(BBSRendering.getColorConsumer(set));
        consumers.setUI(true);
        MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(this.form.blockState.get(), matrices, consumers, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
        consumers.draw();
        consumers.setUI(false);
        consumers.setSubstitute(null);

        matrices.pop();
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        boolean picking = context.isPicking();
        Color tint = new Color().set(context.color);
        BlockState state = this.form.blockState.get();
        int light = picking ? 0 : context.light;
        int overlay = context.overlay;

        tint.mul(this.form.color.get());

        context.stack.push();
        context.stack.translate(-0.5F, 0F, -0.5F);

        if (picking)
        {
            this.drawBlock(state, context.stack, tint, light, overlay, context, false);
        }
        else
        {
            MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);

            /* A soft block is drawn later, back to front, sorted by its center, like any other soft form. */
            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F), () -> this.drawBlock(state, drawStack, tint, light, overlay, null, true)))
            {
                this.drawBlock(state, context.stack, tint, light, overlay, null, false);
            }
        }

        context.stack.pop();

        RenderSystem.enableDepthTest();
    }

    /**
     * @param picking the picking context, or {@code null} when it is not a picking draw
     * @param queued  whether this is the replay of a soft draw, which must not leave blend, colour or depth
     *                state to the entry that follows it
     */
    private void drawBlock(BlockState state, MatrixStack stack, Color tint, int light, int overlay, FormRenderingContext picking, boolean queued)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        try
        {
            if (picking != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(picking, BBSShaders.getPickerModelsProgram());
                    RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
                });
            }
            else
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    RenderSystem.enableBlend();

                    if (queued)
                    {
                        /* The render layer sets its own state; a soft draw wants default blending, no leftover tint and depth on. */
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                        RenderSystem.depthMask(true);
                    }
                });
            }

            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, stack, consumers, light, overlay);
            consumers.draw();
            consumers.setSubstitute(null);
        }
        finally
        {
            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }
}
