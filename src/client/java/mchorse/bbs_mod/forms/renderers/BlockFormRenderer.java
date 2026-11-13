package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBlockHulls;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.DoubleSupplier;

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
        int overlay = OverlayTexture.DEFAULT_UV;

        tint.mul(this.form.color.get());

        /* The colour modifiers: the opacity goes to the tint, the effects are drawn as passes of the block */
        ColorPassPlan formPlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);

        tint.a = formPlan.alphaOfForm(tint.a);

        ColorPassPlan colorPlan = VanillaFormColorPass.effectsOf(formPlan, VanillaFormColorPass.BLOCK);
        GlintTable glint = picking ? null : GlintModifierPlans.tableOf(this.form);
        MatrixStack rootStack = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);

        context.stack.push();
        context.stack.translate(-0.5F, 0F, -0.5F);

        if (picking)
        {
            this.drawBlock(state, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null);
        }
        else
        {
            MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);

            DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F);

            /* With No shading the block is drawn after the shader pack composed the frame; a soft block is drawn
             * later, back to front, sorted by its center, like any other soft form. */
            if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), context.ui, false, true, true, distance, () -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.NOSHADING, colorPlan, rootStack, glint)))
            {
                context.stack.pop();
                RenderSystem.enableDepthTest();

                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance, () -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.SOFT, colorPlan, rootStack, glint)))
            {
                this.drawBlock(state, context.stack, tint, light, overlay, null, SoftDrawMode.LIVE, colorPlan, rootStack, glint);
            }
        }

        context.stack.pop();

        RenderSystem.enableDepthTest();
    }

    /**
     * @param picking the picking context, or {@code null} when it is not a picking draw
     * @param mode    how the draw is made: a queued replay must not leave blend, colour or depth state to the
     *                entry that follows it, and No shading draws with the BBS model shader
     * @param plan    the colour effects to draw, with the block measured in {@code root} (the stack before the block moves its origin)
     */
    private void drawBlock(BlockState state, MatrixStack stack, Color tint, int light, int overlay, FormRenderingContext picking, SoftDrawMode mode, ColorPassPlan plan, MatrixStack root, GlintTable glint)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        OutlineMobShells.Scope shells = null;

        try
        {
            if (picking != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(picking, BBSShaders.getPickerModelsProgram());
                    RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
                });
                consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
                MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, stack, consumers, light, overlay);
                consumers.draw();
                consumers.setSubstitute(null);

                return;
            }

            /* A block the game draws with a block entity renderer (a chest, a bed, a sign): the cuboids it draws are collected as a mob's are, and their shells are drawn when it is done */
            boolean cuboids = OutlineBlockHulls.usesCuboids(state);
            shells = cuboids ? OutlineMobShells.begin(this.form, false, tint.a, stack, light, VanillaFormColorPass.planOf(this.form), VanillaFormColorPass.BLOCK, glint) : null;

            VanillaFormColorPass.run(plan, VanillaFormColorPass.BLOCK, root, tint, light, (program, color, illumination) ->
            {
                ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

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

                    if (effect != null)
                    {
                        RenderSystem.setShader(() -> effect);
                    }
                });
                consumers.setSubstitute(BBSRendering.getColorConsumer(color));
                MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, stack, consumers, illumination, overlay);
                consumers.draw();
                consumers.setSubstitute(null);
            });

            /* The Outline (Geometry): the shells of the cuboids, or the hull of the block when it drew none, after it; a queued draw leaves the depth to the queue */
            boolean collected = shells != null && shells.hasCuboids();

            if (shells != null)
            {
                shells.close();
            }

            if (!collected)
            {
                OutlineBlockHulls.draw(this.form, state, stack, tint.a, light, !mode.queued(), false);
            }

            /* The glint of the modifier, over the block: the block drawn again as the glint layer alone (vanilla has no
             * glint on a block, so there is nothing of its own to mix with). Not with No shading, as for the item. */
            if (mode != SoftDrawMode.NOSHADING)
            {
                GlintAtlasPass.render(glint, tint.a, stack, mode.queued(), light, () ->
                {
                    MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, stack, consumers, light, overlay);
                    consumers.draw();
                }, (program, style, glintImage, mask) ->
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((layer) -> GlintAtlasPass.setup(program, style, glintImage, mask));
                    MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, stack, consumers, light, overlay);
                    consumers.draw();
                    CustomVertexConsumerProvider.clearRunnables();
                    GlintAtlasPass.finish();
                });
            }
        }
        finally
        {
            if (shells != null)
            {
                shells.close();
            }

            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }
}
