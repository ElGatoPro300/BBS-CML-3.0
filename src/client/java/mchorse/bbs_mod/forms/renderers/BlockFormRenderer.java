package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBlockHulls;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.VanillaMeshPass;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Color;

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
        BlockState state = this.form.blockState.get();

        VanillaMeshPass.renderUI(
            context, x1, y1, x2, y2, this.form, this.form.color.get(),
            (matrices) -> matrices.translate(-0.5F, 0F, -0.5F),
            (matrices, consumers) -> this.renderSingleBlock(state, matrices, consumers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY)
        );
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        boolean picking = context.isPicking();
        Color tint = new Color().set(context.color);
        BlockState state = this.form.blockState.get();
        int light = picking ? 0 : context.light;
        int overlay = OverlayTexture.NO_OVERLAY;

        tint.mul(this.form.color.get());

        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        float formOpacity = tint.a;

        tint.a = formPlan.alphaOfForm(tint.a);

        ColorPassPlan colorPlan = VanillaFormColorPass.layerEffectsOf(formPlan, VanillaFormColorPass.BLOCK);
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
        PoseStack rootStack = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);

        context.stack.pushPose();

        try
        {
            context.stack.translate(-0.5F, 0F, -0.5F);

            if (picking)
            {
                if (OutlineBodyMask.drawing())
                {
                    OutlineBlockHulls.drawIntoMask(state, context.stack);
                }

                if (OutlineBodyMask.drawing() && OutlineBlockHulls.usesCuboids(state))
                {
                    try (OutlineMobShells.Scope mask = OutlineMobShells.beginMask(this.form, context.stack, light, OutlineBlockHulls.CORNER))
                    {
                        this.drawBlock(state, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, tint.a);
                    }
                }
                else
                {
                    this.drawBlock(state, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, tint.a);
                }

                return;
            }

            PoseStack drawStack = SoftFlatDraw.copyOf(context.stack);
            DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F);

            OutlineBlockHulls.capture(this.form, state, drawStack);

            if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), context.ui, false, true, true, distance,
                () -> VanillaFormColorPass.forcingNativePrograms(() -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.NOSHADING, colorPlan, rootStack, glint, formOpacity))))
            {
                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance,
                () -> this.drawBlock(state, drawStack, tint, light, overlay, null, SoftDrawMode.SOFT, colorPlan, rootStack, glint, formOpacity)))
            {
                this.drawBlock(state, context.stack, tint, light, overlay, null, SoftDrawMode.LIVE, colorPlan, rootStack, glint, formOpacity);
            }
        }
        finally
        {
            context.stack.popPose();
            GlStateManager._enableDepthTest();
        }
    }

    private void drawBlock(BlockState state, PoseStack stack, Color tint, int light, int overlay, FormRenderingContext picking, SoftDrawMode mode, ColorPassPlan plan, PoseStack root, GlintTable glint, float formOpacity)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        VanillaMeshPass.MeshDraw mesh = (matrices, provider, illumination, ov) ->
            this.renderSingleBlock(state, matrices, provider, illumination, ov);
        OutlineMobShells.Scope shells = null;

        try
        {
            if (picking != null)
            {
                VanillaMeshPass.drawPicking(stack, tint, light, overlay, () -> this.setupTarget(picking, BBSShaders.getPickerModelsProgram()), mesh);

                return;
            }

            boolean cuboids = OutlineBlockHulls.usesCuboids(state);
            shells = cuboids ? OutlineMobShells.begin(this.form, false, formOpacity, stack, light, VanillaFormColorPass.wholePlanOf(this.form), OutlineBlockHulls.CORNER, glint == null ? null : GlintModifierPlans.tableOf(this.form)) : null;

            if (shells != null || !SoftFlatDraw.hiddenBody(tint.a, false, false))
            {
                PackColorPasses.run(plan, VanillaFormColorPass.BLOCK, root, tint, light,
                    (color, illumination, hook) -> VanillaMeshPass.drawLayers(stack, color, illumination, overlay, null, mode, hook, mesh),
                    (effect, color, illumination) -> VanillaMeshPass.drawLayers(stack, color, illumination, overlay, effect, mode, null, mesh));
            }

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
                GlintAtlasPass.render(glint, tint.a, stack, mode.queued(), light, () ->
                {
                    mesh.draw(stack, consumers, light, overlay);
                    consumers.endBatch();
                }, (program, style, glintImage, mask) ->
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((layer) -> GlintAtlasPass.setup(program, style, glintImage, mask));
                    mesh.draw(stack, consumers, light, overlay);
                    consumers.endBatch();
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
