package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBlockHulls;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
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
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Consumer;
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
        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        /* The block takes the effects that reach the render layer 0; the outline takes the ones that reach it */
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        float formOpacity = tint.a;

        tint.a = formPlan.alphaOfForm(tint.a);

        /* With a shader pack the effects go through the layers of the pack (see PackColorPasses), the luminous paints after the frame is composed (deferLuminous) */
        ColorPassPlan colorPlan = VanillaFormColorPass.layerEffectsOf(formPlan, VanillaFormColorPass.BLOCK);
        ColorPassPlan luminous = VanillaFormColorPass.luminousAfterPack(formPlan, VanillaFormColorPass.BLOCK);
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
        GlintTable shellGlint = picking ? null : GlintModifierPlans.tableOf(this.form);
        MatrixStack rootStack = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);

        context.stack.push();
        context.stack.translate(-0.5F, 0F, -0.5F);

        if (picking)
        {
            /* The silhouette of a group of forms is being made: the hull of the block, or the cuboids it draws, go into it as they are */
            if (OutlineBodyMask.drawing())
            {
                OutlineBlockHulls.drawIntoMask(state, context.stack);
            }

            if (OutlineBodyMask.drawing() && OutlineBlockHulls.usesCuboids(state))
            {
                try (OutlineMobShells.Scope mask = OutlineMobShells.beginMask(this.form, context.stack, light, OutlineBlockHulls.CORNER))
                {
                    this.drawBlock(state, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, ColorPassPlan.EMPTY);
                }
            }
            else
            {
                this.drawBlock(state, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, ColorPassPlan.EMPTY);
            }
        }
        else
        {
            MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);

            DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F);

            /* The hull of the block in the contour of a Visual outline, now: a queued draw is replayed after the scope of the outline closed */
            OutlineBlockHulls.capture(this.form, state, drawStack);

            /* With No shading the block is drawn after the shader pack composed the frame; a soft block is drawn
             * later, back to front, sorted by its center, like any other soft form. */
            if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), context.ui, false, true, true, distance, () -> VanillaFormColorPass.forcingNativePrograms(() -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.NOSHADING, colorPlan, rootStack, glint, ColorPassPlan.EMPTY, formOpacity))))
            {
                context.stack.pop();
                RenderSystem.enableDepthTest();

                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance, () -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.SOFT, colorPlan, rootStack, glint, luminous, formOpacity)))
            {
                this.drawBlock(state, context.stack, tint, light, overlay, null, SoftDrawMode.LIVE, colorPlan, rootStack, glint, luminous, formOpacity);
            }
        }

        context.stack.pop();

        RenderSystem.enableDepthTest();
    }

    /** The layers of the block drawn once, with the program an effect chose ({@code null}: the ones of vanilla). */
    private void drawLayers(BlockState state, MatrixStack stack, Color color, int illumination, int overlay, ShaderProgram effect, SoftDrawMode mode, Consumer<RenderLayer> pack)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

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

            /* The effects of a pass of a shader pack go into the program the layer chose, after the state of the draw */
            if (pack != null)
            {
                pack.accept(layer);
            }
        });
        consumers.setSubstitute(BBSRendering.getColorConsumer(color));
        MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, stack, consumers, illumination, overlay);
        consumers.draw();
        consumers.setSubstitute(null);
    }

    /**
     * The luminous paints of the form with a shader pack: flat color over the block, drawn after the pack composed the frame with the programs of the mod (the pack would light a paint again),
     * with the depth of the scene, pulled a little toward the camera.
     */
    private void deferLuminous(BlockState state, MatrixStack stack, Color tint, int overlay, ColorPassPlan luminous, MatrixStack root)
    {
        if (luminous.isEmpty() || root == null)
        {
            return;
        }

        MatrixStack drawStack = SoftFlatDraw.copyOf(stack);
        Color color = tint.copy();

        SoftFlatDraw.deferPostComposite(false, false, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F), () -> VanillaFormColorPass.forcingNativePrograms(() ->
        {
            RenderSystem.polygonOffset(-1F, -1F);
            RenderSystem.enablePolygonOffset();

            try
            {
                /* Only the paints: the block itself was drawn by the pack */
                ModelSurfaceColorPass.renderAddedPasses(luminous, VanillaFormColorPass.BLOCK, root, VanillaFormColorPass.PLAIN, color,
                    (program, shade, illumination) -> this.drawLayers(state, drawStack, shade, illumination, overlay, VanillaFormColorPass.shaderOf(program), SoftDrawMode.NOSHADING, null));
            }
            finally
            {
                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0F, 0F);
            }
        }));
    }

    /**
     * @param picking the picking context, or {@code null} when it is not a picking draw
     * @param mode    how the draw is made: a queued replay must not leave blend, colour or depth state to the
     *                entry that follows it, and No shading draws with the BBS model shader
     * @param plan    the colour effects to draw, with the block measured in {@code root} (the stack before the block moves its origin)
     * @param luminous the luminous paints that a shader pack leaves for after the frame, or none
     */
    private void drawBlock(BlockState state, MatrixStack stack, Color tint, int light, int overlay, FormRenderingContext picking, SoftDrawMode mode, ColorPassPlan plan, MatrixStack root, GlintTable glint, ColorPassPlan luminous)
    {
        this.drawBlock(state, stack, tint, light, overlay, picking, mode, plan, root, glint, luminous, tint.a);
    }

    /** @param formOpacity the opacity of the form before the Color Alpha modifiers, which the outline takes the alphas that reach it from (render layers) */
    private void drawBlock(BlockState state, MatrixStack stack, Color tint, int light, int overlay, FormRenderingContext picking, SoftDrawMode mode, ColorPassPlan plan, MatrixStack root, GlintTable glint, ColorPassPlan luminous, float formOpacity)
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
            shells = cuboids ? OutlineMobShells.begin(this.form, false, formOpacity, stack, light, VanillaFormColorPass.wholePlanOf(this.form), OutlineBlockHulls.CORNER, glint == null ? null : GlintModifierPlans.tableOf(this.form)) : null;

            /* A block with no opacity draws no body (its invisible fragments would still write depth and cut what is drawn after it); the cuboids of a built-in model are collected by the draw */
            if (shells != null || !SoftFlatDraw.hiddenBody(tint.a, false, false))
            {
                PackColorPasses.run(plan, VanillaFormColorPass.BLOCK, root, tint, light,
                    (color, illumination, hook) -> this.drawLayers(state, stack, color, illumination, overlay, null, mode, hook),
                    (effect, color, illumination) -> this.drawLayers(state, stack, color, illumination, overlay, effect, mode, null));
            }

            /* The Outline (Geometry): the shells of the cuboids, or the hull of the block when it drew none, after it; a queued draw leaves the depth to the queue */
            boolean collected = shells != null && shells.hasCuboids();

            if (shells != null)
            {
                shells.close();
            }

            if (!collected)
            {
                OutlineBlockHulls.draw(this.form, state, stack, tint.a, formOpacity, light, !mode.queued(), false);
            }

            if (mode != SoftDrawMode.NOSHADING)
            {
                this.deferLuminous(state, stack, tint, overlay, luminous, root);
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
