package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawMode;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintVanillaPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineItemHulls;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.DoubleSupplier;

public class ItemFormRenderer extends FormRenderer<ItemForm>
{
    public ItemFormRenderer(ItemForm form)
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

        matrices.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
        matrices.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        Color set = this.form.color.get();

        consumers.setSubstitute(BBSRendering.getColorConsumer(set));
        consumers.setUI(true);
        MinecraftClient.getInstance().getItemRenderer().renderItem(this.form.stack.get(), this.form.modelTransform.get(), LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, matrices, consumers, MinecraftClient.getInstance().world, 0);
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
        ItemStack stack = this.form.stack.get();
        ModelTransformationMode mode = this.form.modelTransform.get();
        World world = context.entity.getWorld();
        int light = picking ? 0 : context.light;
        /* An item is never tinted by the hurt overlay of the entity carrying it */
        int overlay = OverlayTexture.DEFAULT_UV;

        tint.mul(this.form.color.get());

        /* The colour modifiers: the opacity goes to the tint, the effects are drawn as passes of the item */
        ColorPassPlan formPlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);

        tint.a = formPlan.alphaOfForm(tint.a);

        ColorPassPlan colorPlan = VanillaFormColorPass.effectsOf(formPlan, VanillaFormColorPass.ITEM);
        GlintTable glint = picking ? null : GlintModifierPlans.tableOf(this.form);
        MatrixStack rootStack = colorPlan.isEmpty() ? null : SoftFlatDraw.copyOf(context.stack);

        context.stack.push();

        if (picking)
        {
            this.drawItem(stack, mode, world, context.stack, tint, light, overlay, context, SoftDrawMode.LIVE, ColorPassPlan.EMPTY, null, null);
        }
        else
        {
            MatrixStack drawStack = SoftFlatDraw.copyOf(context.stack);

            DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack);

            /* With No shading the item is drawn after the shader pack composed the frame; a soft item is drawn
             * later, back to front, sorted by its origin, like any other soft form. */
            if (SoftFlatDraw.tryDeferPostComposite(tint.a, this.form.noshadingOpacity.get(), context.ui, false, true, true, distance, () -> this.drawItem(stack, mode, world, drawStack, tint, light, overlay, null, SoftDrawMode.NOSHADING, colorPlan, rootStack, glint)))
            {
                context.stack.pop();
                RenderSystem.enableDepthTest();

                return;
            }

            if (!SoftFlatDraw.tryDefer(tint.a, context.ui, false, true, distance, () -> this.drawItem(stack, mode, world, drawStack, tint, light, overlay, null, SoftDrawMode.SOFT, colorPlan, rootStack, glint)))
            {
                this.drawItem(stack, mode, world, context.stack, tint, light, overlay, null, SoftDrawMode.LIVE, colorPlan, rootStack, glint);
            }
        }

        context.stack.pop();

        RenderSystem.enableDepthTest();
    }

    /**
     * @param picking the picking context, or {@code null} when it is not a picking draw
     * @param drawMode how the draw is made: a queued replay must not leave blend, colour or depth state to the
     *                 entry that follows it, and No shading draws with the BBS model shader
     * @param plan the colour effects to draw, with the item measured in {@code root}
     */
    private void drawItem(ItemStack stack, ModelTransformationMode mode, World world, MatrixStack matrices, Color tint, int light, int overlay, FormRenderingContext picking, SoftDrawMode drawMode, ColorPassPlan plan, MatrixStack root, GlintTable glint)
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
                MinecraftClient.getInstance().getItemRenderer().renderItem(stack, mode, light, overlay, matrices, consumers, world, 0);
                consumers.draw();
                consumers.setSubstitute(null);

                return;
            }

            /* An item the game draws with a built-in model (a shield, a trident, a banner): the cuboids it draws are collected as a mob's are, and their shells are drawn when it is done */
            shells = OutlineItemHulls.usesCuboids(stack, world) ? OutlineMobShells.begin(this.form, false, tint.a, matrices, light, VanillaFormColorPass.planOf(this.form), VanillaFormColorPass.ITEM, glint) : null;

            VanillaFormColorPass.run(plan, VanillaFormColorPass.ITEM, root, tint, light, (program, color, illumination) ->
            {
                ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    RenderSystem.enableBlend();

                    if (drawMode.queued())
                    {
                        /* The render layer sets its own state; a soft draw wants default blending, no leftover tint and depth on. */
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                        RenderSystem.depthMask(true);
                    }

                    if (drawMode == SoftDrawMode.NOSHADING)
                    {
                        RenderSystem.setShader(BBSShaders::getModel);
                    }

                    if (effect != null)
                    {
                        RenderSystem.setShader(() -> effect);
                    }
                });
                consumers.setSubstitute(BBSRendering.getColorConsumer(color));
                MinecraftClient.getInstance().getItemRenderer().renderItem(stack, mode, illumination, overlay, matrices, consumers, world, 0);
                consumers.draw();
                consumers.setSubstitute(null);
            });

            /* The Outline (Geometry): the shells of the cuboids of a built-in model, or the outline of the item, after it; a queued draw leaves the depth to the queue */
            if (shells != null)
            {
                shells.close();
            }

            OutlineItemHulls.draw(this.form, stack, mode, world, matrices, tint.a, light, !drawMode.queued(), false);

            /* The glint of the modifier, over the item: the item drawn again as the glint layer alone. With No shading the
             * item is drawn after the pack composed the frame, where the glint of the pack has nothing to draw on. */
            if (drawMode != SoftDrawMode.NOSHADING)
            {
                GlintVanillaPass.render(glint, tint.a, GlintFamily.ITEM, drawMode.queued(), () ->
                {
                    MinecraftClient.getInstance().getItemRenderer().renderItem(stack, mode, light, overlay, matrices, consumers, world, 0);
                    consumers.draw();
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
