package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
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
        matrices.translate(-0.5F, 0F, -0.5F);

        matrices.last().normal().getScale(Vectors.EMPTY_3F);
        matrices.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Color set = this.form.color.get();

        consumers.setSubstitute(BBSRendering.getColorConsumer(set));
        consumers.setUI(true);
        this.renderSingleBlock(this.form.blockState.get(), matrices, consumers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        consumers.endBatch();
        consumers.setUI(false);
        consumers.setSubstitute(null);

        matrices.popPose();
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        int light = context.light;

        context.stack.pushPose();
        context.stack.translate(-0.5F, 0F, -0.5F);

        try
        {
            if (context.isPicking())
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(context, BBSShaders.getPickerModelsProgram());
                });

                light = 0;
            }
            else
            {
                CustomVertexConsumerProvider.hijackVertexFormat((l) -> GlStateManager._enableBlend(0));
            }

            Color set = this.form.color.get();
            Color tint = new Color().set(context.color);

            tint.mul(set);

            consumers.setSubstitute(BBSRendering.getColorConsumer(tint));
            this.renderSingleBlock(this.form.blockState.get(), context.stack, consumers, light, context.overlay);
            consumers.endBatch();
            consumers.setSubstitute(null);
        }
        finally
        {
            CustomVertexConsumerProvider.clearRunnables();
        }

        context.stack.popPose();

        GlStateManager._enableDepthTest();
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
