package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.client.render.ItemRenderHelper;
import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintVanillaPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.renderers.item.ItemRenderStateAdapter;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineItemHulls;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.VanillaMeshPass;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.bevel.FormBevels;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import java.util.List;
import java.util.function.DoubleSupplier;

public class ItemFormRenderer extends FormRenderer<ItemForm>
{
    private static final int FACES = 128;

    private final ItemRenderStateAdapter stateAdapter = new ItemRenderStateAdapter();

    public ItemFormRenderer(ItemForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        World world = MinecraftClient.getInstance().world;
        ItemStack stack = this.stateAdapter.prepareStack(this.form);
        LivingEntity user = this.stateAdapter.prepareEntity(this.form, stack, world);
        ItemDisplayContext mode = this.form.modelTransform.get();

        VanillaMeshPass.renderUI(
            context, x1, y1, x2, y2, this.form, this.form.color.get(),
            (matrices) -> matrices.translate(0F, 0.8F, 0F),
            (matrices, consumers) -> ItemRenderHelper.renderItem(
                stack, mode, matrices, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, world, user, true
            )
        );
    }

    /** The outline of a flat item has the most. */
    @Override
    public int faceCount()
    {
        return FACES;
    }

    @Override
    public int averageColor()
    {
        return AverageColors.item(this.stateAdapter.prepareStack(this.form), this.form.color.get());
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        MatrixStack stack = new MatrixStack();
        ItemDisplayContext mode = this.form.modelTransform.get();

        stack.peek().getPositionMatrix().set(root);
        DrawnParts.item(out, bone, this.stateAdapter.prepareStack(this.form), MinecraftClient.getInstance().world, null, mode, false, stack, null);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        this.renderHeldItem(context, false);
    }

    /** Draws item geometry in an explicitly placed hand scene, including native mesh picking. */
    public void renderHeldItem(FormRenderingContext context, boolean leftHanded)
    {
        boolean picking = context.isPicking();
        Color tint = new Color().set(context.color);
        World world = context.entity.getWorld();
        ItemStack stack = this.stateAdapter.prepareStack(this.form);
        LivingEntity user = this.stateAdapter.prepareEntity(this.form, stack, world);
        ItemDisplayContext mode = this.form.modelTransform.get();
        int light = picking ? 0 : this.resolveLight(context.light);
        /* An item is never tinted by the hurt overlay of the entity carrying it */
        int overlay = OverlayTexture.DEFAULT_UV;

        tint.mul(this.form.color.get());

        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        float formOpacity = tint.a;

        tint.a = formPlan.alphaOfForm(tint.a);

        ColorPassPlan colorPlan = VanillaFormColorPass.layerEffectsOf(formPlan, VanillaFormColorPass.ITEM);
        EdgeAmount edges = FormBevels.whole(this.form, context.stack.peek().getPositionMatrix());
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
        MatrixStack rootStack = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);

        context.stack.push();

        try
        {
            if (picking)
            {
                boolean collected = false;

                if (OutlineBodyMask.drawing())
                {
                    OutlineItemHulls.drawIntoMask(stack, mode, world, context.stack);

                    if (OutlineItemHulls.usesCuboids(stack, world))
                    {
                        try (OutlineMobShells.Scope mask = OutlineMobShells.beginMask(this.form, context.stack, light, VanillaFormColorPass.ITEM))
                        {
                            this.drawItem(user, stack, mode, leftHanded, world, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, tint.a, edges);
                        }

                        collected = true;
                    }
                }

                if (!collected)
                {
                    this.drawItem(user, stack, mode, leftHanded, world, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null, tint.a, edges);
                }

                return;
            }

            MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);
            DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack);

            OutlineItemHulls.capture(this.form, stack, mode, world, drawStack);

            if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), context.ui, false, true, true, distance,
                () -> VanillaFormColorPass.forcingNativePrograms(() -> this.drawItem(user, stack, mode, leftHanded, world, drawStack, tint, light, overlay, null, SoftDrawMode.NOSHADING, colorPlan, rootStack, glint, formOpacity, edges))))
            {
                this.foresee(user, stack, mode, leftHanded, world, drawStack, light, overlay, edges);

                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance,
                () -> this.drawItem(user, stack, mode, leftHanded, world, drawStack, tint, light, overlay, null, SoftDrawMode.SOFT, colorPlan, rootStack, glint, formOpacity, edges)))
            {
                this.drawItem(user, stack, mode, leftHanded, world, context.stack, tint, light, overlay, null, SoftDrawMode.LIVE, colorPlan, rootStack, glint, formOpacity, edges);
            }
            else
            {
                this.foresee(user, stack, mode, leftHanded, world, drawStack, light, overlay, edges);
            }
        }
        finally
        {
            context.stack.pop();
            GlStateManager._enableDepthTest();
        }
    }

    /** The item waits in a queue: what is stuck to it can ask where its faces are. */
    private void foresee(LivingEntity user, ItemStack stack, ItemDisplayContext mode, boolean leftHanded, World world, MatrixStack matrices, int light, int overlay, EdgeAmount edges)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        consumers.foresee(() -> consumers.rounding(edges, () -> CastRod.during(CastRod.of(this.form, stack, null), () ->
            EntityPreviewRenderHelper.renderTo(consumers, (queue) ->
            {
                ItemRenderState state = new ItemRenderState();

                MinecraftClient.getInstance().getItemModelManager().clearAndUpdate(state, stack, mode, world, user, 0);
                state.render(matrices, queue, light, overlay, 0);
            }))));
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

    private void drawItem(
        LivingEntity user,
        ItemStack stack,
        ItemDisplayContext mode,
        boolean leftHanded,
        World world,
        MatrixStack matrices,
        Color tint,
        int light,
        int overlay,
        FormRenderingContext picking,
        SoftDrawMode drawMode,
        ColorPassPlan plan,
        MatrixStack root,
        GlintTable glint,
        float formOpacity,
        EdgeAmount edges
    )
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        boolean cast = CastRod.of(this.form, stack, null);
        VanillaMeshPass.MeshDraw mesh = (ms, provider, illumination, ov) -> provider.rounding(edges, () -> CastRod.during(cast, () ->
            ItemRenderHelper.renderItem(stack, mode, ms, illumination, ov, world, user, true)));
        OutlineMobShells.Scope shells = null;

        try
        {
            if (picking != null)
            {
                VanillaMeshPass.drawPicking(matrices, tint, light, overlay, () -> this.setupTarget(picking, BBSShaders.getPickerModelsProgram()), mesh);

                return;
            }

            shells = OutlineItemHulls.usesCuboids(stack, world)
                ? OutlineMobShells.begin(this.form, false, formOpacity, matrices, light, VanillaFormColorPass.wholePlanOf(this.form), VanillaFormColorPass.ITEM, glint == null ? null : GlintModifierPlans.tableOf(this.form))
                : null;

            if (shells != null || !SoftFlatDraw.hiddenBody(tint.a, false, false))
            {
                PackColorPasses.run(plan, VanillaFormColorPass.ITEM, root, tint, light,
                    (color, illumination, hook) -> VanillaMeshPass.drawLayers(matrices, color, illumination, overlay, null, drawMode, hook, mesh),
                    (effect, color, illumination) -> VanillaMeshPass.drawLayers(matrices, color, illumination, overlay, effect, drawMode, null, mesh));
            }

            if (shells != null)
            {
                shells.close();
            }

            OutlineItemHulls.draw(this.form, stack, mode, world, matrices, tint.a, formOpacity, light, !drawMode.queued(), false);

            if (drawMode != SoftDrawMode.NOSHADING)
            {
                /* A soft item writes no depth where the glint could find it, so the glint tests less or equal and covered the whole quad: the layers carry the mask by the alpha of the texture of
                 * the item, which leaves out the transparent texels: the program of the pack when there is one, the one of BBS when there is not (see GlintLayers#maskedLayerOf) */
                Runnable glintDraw = () -> GlintVanillaPass.render(glint, tint.a, GlintFamily.ITEM, drawMode.queued(), () ->
                {
                    mesh.draw(matrices, consumers, light, overlay);
                    consumers.draw();
                });

                if (drawMode.queued())
                {
                    GlintLayers.withMasks(glintDraw);
                }
                else
                {
                    glintDraw.run();
                }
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
