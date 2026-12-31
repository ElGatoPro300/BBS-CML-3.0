package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAtlasPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.forms.renderers.block.BlockFormMeshDrawer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBlockHulls;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.VanillaMeshPass;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.bevel.FormBevels;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;
import java.util.function.DoubleSupplier;

public class BlockFormRenderer extends FormRenderer<BlockForm>
{
    private final BlockFormMeshDrawer meshDrawer = new BlockFormMeshDrawer();

    public BlockFormRenderer(BlockForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        BlockState state = this.form.blockState.get();
        BlockGridLayout layout = BlockGridLayout.from(this.form);
        float invScale = layout.isRepeated() ? (1F / Math.max(1F, layout.maxSpan())) : 1F;

        VanillaMeshPass.renderUI(
            context, x1, y1, x2, y2, this.form, this.form.color.get(),
            (matrices) ->
            {
                if (invScale < 1F)
                {
                    matrices.scale(invScale, invScale, invScale);
                }

                matrices.translate(-0.5F, 0F, -0.5F);
            },
            (matrices, consumers) -> this.meshDrawer.draw(
                this.form, state, matrices, consumers,
                LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV,
                context.getTransition(), true
            )
        );
    }

    @Override
    public int faceCount()
    {
        return this.meshDrawer.faceCount(this.form);
    }

    @Override
    public int averageColor()
    {
        return AverageColors.block(this.form.blockState.get(), this.form.color.get());
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        DrawnParts.add(out, bone, VanillaFormColorPass.BLOCK, root);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        GeometryStream stream = consumers.getStream();

        /* Its faces and its outline are measured from the corner of the block, so the same pixels of both dissolve */
        consumers.deforming(stream == null ? null : stream.at(new Matrix4f(context.stack.peek().getPositionMatrix()).translate(-0.5F, 0F, -0.5F)), () -> this.renderBlock(context));
    }

    private void renderBlock(FormRenderingContext context)
    {
        boolean picking = context.isPicking();
        Color tint = new Color().set(context.color);
        BlockState state = this.form.blockState.get();
        int light = picking ? 0 : this.resolveLight(context.light);
        int overlay = OverlayTexture.DEFAULT_UV;
        float transition = context.getTransition();

        tint.mul(this.form.color.get());

        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        float formOpacity = tint.a;

        tint.a = formPlan.alphaOfForm(tint.a);

        ColorPassPlan colorPlan = VanillaFormColorPass.layerEffectsOf(formPlan, VanillaFormColorPass.BLOCK);
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
        EdgeAmount edges = FormBevels.whole(this.form, context.stack.peek().getPositionMatrix());
        MatrixStack rootStack = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);

        context.stack.push();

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
                        this.drawBlock(state, context.stack, tint, light, overlay, transition, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, tint.a, edges);
                    }
                }
                else
                {
                    this.drawBlock(state, context.stack, tint, light, overlay, transition, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, tint.a, edges);
                }

                return;
            }

            MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);
            DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F);

            OutlineBlockHulls.capture(this.form, state, drawStack);

            if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), context.ui, false, true, true, distance,
                () -> VanillaFormColorPass.forcingNativePrograms(() -> this.drawBlock(state, drawStack, tint, light, overlay, transition, null, SoftDrawMode.NOSHADING, colorPlan, rootStack, glint, formOpacity, edges))))
            {
                this.foresee(state, drawStack, light, overlay, transition, edges);

                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance,
                () -> this.drawBlock(state, drawStack, tint, light, overlay, transition, null, SoftDrawMode.SOFT, colorPlan, rootStack, glint, formOpacity, edges)))
            {
                this.drawBlock(state, context.stack, tint, light, overlay, transition, null, SoftDrawMode.LIVE, colorPlan, rootStack, glint, formOpacity, edges);
            }
            else
            {
                this.foresee(state, drawStack, light, overlay, transition, edges);
            }
        }
        finally
        {
            context.stack.pop();
            RenderSystem.enableDepthTest();
        }
    }

    /** The block waits in a queue: what is stuck to it can ask where its faces are. */
    private void foresee(BlockState state, MatrixStack matrices, int light, int overlay, float transition, EdgeAmount edges)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        consumers.foresee(() -> consumers.rounding(edges, () -> this.meshDrawer.draw(this.form, state, matrices, consumers, light, overlay, transition, false)));
    }

    private int resolveLight(int contextLight)
    {
        if (this.form.emitLight.get())
        {
            int blockLight = Math.max(0, Math.min(15, this.form.lightIntensity.get()));

            return (contextLight & 0xFFFF0000) | (blockLight << 4);
        }

        return contextLight;
    }

    private void drawBlock(
        BlockState state,
        MatrixStack stack,
        Color tint,
        int light,
        int overlay,
        float transition,
        FormRenderingContext picking,
        SoftDrawMode mode,
        ColorPassPlan plan,
        MatrixStack root,
        GlintTable glint,
        float formOpacity,
        EdgeAmount edges
    )
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        VanillaMeshPass.MeshDraw mesh = (matrices, provider, illumination, ov) ->
            provider.rounding(edges, () -> this.meshDrawer.draw(this.form, state, matrices, provider, illumination, ov, transition, picking == null));
        VanillaMeshPass.MeshDraw glintMesh = (matrices, provider, illumination, ov) ->
            provider.rounding(edges, () -> this.meshDrawer.draw(this.form, state, matrices, provider, illumination, ov, transition, false));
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
                    glintMesh.draw(stack, consumers, light, overlay);
                    consumers.draw();
                }, (program, style, glintImage, mask) ->
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((layer) -> GlintAtlasPass.setup(program, style, glintImage, mask));
                    glintMesh.draw(stack, consumers, light, overlay);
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
