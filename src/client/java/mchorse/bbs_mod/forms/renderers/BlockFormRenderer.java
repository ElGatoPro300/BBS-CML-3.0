package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import java.util.ArrayList;
import java.util.List;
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
        context.batcher.flush();

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        PoseStack matrices = new PoseStack();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        matrices.pushPose();
        MatrixStackUtils.multiply(matrices, uiMatrix);
        matrices.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());
        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), matrices, false);

        matrices.translate(-0.5F, 0F, -0.5F);

        matrices.last().normal().getScale(Vectors.EMPTY_3F);
        matrices.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Color set = this.form.color.get();

        consumers.setSubstitute(BBSRendering.getColorConsumer(set));
        consumers.setUI(true);
        colors.run(() ->
        {
            this.renderSingleBlock(this.form.blockState.get(), matrices, consumers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            consumers.endBatch();
        });
        consumers.setUI(false);
        consumers.setSubstitute(null);

        matrices.popPose();
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        boolean picking = context.isPicking();
        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), context.stack, picking);
        Color tint = new Color().set(context.color);
        BlockState state = this.form.blockState.get();
        int light = picking ? 0 : context.light;
        int overlay = OverlayTexture.NO_OVERLAY;

        tint.mul(this.form.color.get());

        context.stack.pushPose();
        context.stack.translate(-0.5F, 0F, -0.5F);

        if (picking)
        {
            colors.run(() -> this.drawBlock(state, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE));
        }
        else
        {
            PoseStack drawStack = SoftFlatDraw.copyOf(context.stack);

            DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F);

            /* With No shading the block is drawn after the shader pack composed the frame; a soft block is drawn
             * later, back to front, sorted by its center, like any other soft form. */
            if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), context.ui, false, true, true, distance, () -> colors.run(() -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.NOSHADING))))
            {
                context.stack.popPose();
                GlStateManager._enableDepthTest();

                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance, () -> colors.run(() -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.SOFT))))
            {
                colors.run(() -> this.drawBlock(state, context.stack, tint, light, overlay, null, SoftDrawMode.LIVE));
            }
        }

        context.stack.popPose();

        GlStateManager._enableDepthTest();
    }

    /**
     * @param picking the picking context, or {@code null} when it is not a picking draw
     * @param mode    how the draw is made: a queued replay must not leave blend, colour or depth state to the
     *                entry that follows it, and No shading draws with the BBS model shader
     */
    private void drawBlock(BlockState state, PoseStack stack, Color tint, int light, int overlay, FormRenderingContext picking, SoftDrawMode mode)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        try (CustomVertexConsumerProvider.LayerScope layers = consumers.withLayerState(mode == SoftDrawMode.NOSHADING ? BBSShaders.getModelCapturePipeline() : null, null, null, false))
        {
            if (picking != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(picking, BBSShaders.getPickerModelsProgram());

                });
            }
            else
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    GlStateManager._enableBlend(0);

                    if (mode.queued())
                    {
                        /* The render layer sets its own state; a soft draw wants default blending, no leftover tint and depth on. */
                        GlStateManager._blendFuncSeparate(770, 771, 1, 0);
                        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
                        GlStateManager._depthMask(true);
                    }

                });
            }

            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            this.renderSingleBlock(state, stack, consumers, light, overlay);
            consumers.endBatch();
            consumers.setSubstitute(null);
        }
        finally
        {
            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }

    private void renderSingleBlock(BlockState blockState, PoseStack stack, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(blockState);

        if (model == null)
        {
            return;
        }

        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(42L), parts);
        ChunkSectionLayer layer = ChunkSectionLayer.SOLID;

        outer: for (BlockStateModelPart part : parts)
        {
            for (Direction direction : Direction.values())
            {
                for (BakedQuad quad : part.getQuads(direction))
                {
                    layer = quad.materialInfo().layer();
                    break outer;
                }
            }

            for (BakedQuad quad : part.getQuads(null))
            {
                layer = quad.materialInfo().layer();
                break outer;
            }
        }

        RenderType renderType = layer == ChunkSectionLayer.TRANSLUCENT ? Sheets.translucentBlockItemSheet() : Sheets.cutoutBlockItemSheet();
        VertexConsumer buffer = consumers.getBuffer(renderType);
        QuadInstance instance = new QuadInstance();
        int[] tints = getTints(blockState);

        instance.setLightCoords(light);
        instance.setOverlayCoords(overlay);

        for (BlockStateModelPart part : parts)
        {
            for (Direction direction : Direction.values())
            {
                for (BakedQuad quad : part.getQuads(direction))
                {
                    putQuad(buffer, stack, quad, instance, tints);
                }
            }

            for (BakedQuad quad : part.getQuads(null))
            {
                putQuad(buffer, stack, quad, instance, tints);
            }
        }
    }

    /** Default (out of world) colors of the block's tint layers, such as the green of grass. */
    private static int[] getTints(BlockState blockState)
    {
        List<BlockTintSource> sources = Minecraft.getInstance().getBlockColors().getTintSources(blockState);
        int[] tints = new int[sources.size()];

        for (int i = 0; i < tints.length; i++)
        {
            tints[i] = ARGB.opaque(sources.get(i).color(blockState));
        }

        return tints;
    }

    private static void putQuad(VertexConsumer buffer, PoseStack stack, BakedQuad quad, QuadInstance instance, int[] tints)
    {
        int tint = quad.materialInfo().tintIndex();

        instance.setColor(tint >= 0 && tint < tints.length ? tints[tint] : 0xFFFFFFFF);
        buffer.putBakedQuad(stack.last(), quad, instance);
    }
}
