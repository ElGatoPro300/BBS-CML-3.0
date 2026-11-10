package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatPass;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.function.Supplier;

public class ExtrudedFormRenderer extends FormRenderer<ExtrudedForm>
{
    public ExtrudedFormRenderer(ExtrudedForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        MatrixStack stack = context.batcher.getContext().getMatrices();

        stack.push();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        this.applyTransforms(uiMatrix, context.getTransition());
        MatrixStackUtils.multiply(stack, uiMatrix);
        stack.translate(0F, 1F, 0F);
        stack.scale(1.5F, 1.5F, 4F);
        stack.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());

        /* Shading fix */
        stack.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
        stack.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        this.renderModel(BBSShaders::getModel,
            stack,
            OverlayTexture.DEFAULT_UV, LightmapTextureManager.MAX_LIGHT_COORDINATE, Colors.WHITE,
            context.getTransition(), true, false
        );
        RenderSystem.depthFunc(GL11.GL_ALWAYS);

        stack.pop();
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        boolean shading = this.form.shading.get();

        if (BBSRendering.isIrisWorldShadersEnabled())
        {
            shading = true;
        }

        Supplier<ShaderProgram> shader = this.getShader(context,
            shading ? GameRenderer::getRenderTypeEntityTranslucentProgram : GameRenderer::getPositionTexColorProgram,
            shading ? BBSShaders::getPickerBillboardProgram : BBSShaders::getPickerBillboardNoShadingProgram
        );

        this.renderModel(shader, context.stack, context.overlay, context.light, context.color, context.getTransition(), context.ui, context.stencilMap != null);
    }

    private void renderModel(Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, float transition, boolean ui, boolean picking)
    {
        Link texture = this.form.texture.get();
        ModelVAO data = BBSModClient.getTextures().getExtruder().get(texture);

        if (data != null)
        {
            if (this.form.billboard.get())
            {
                MatrixStackUtils.billboard(matrices);
            }

            Color color = Colors.COLOR.set(overlayColor, true);
            Color formColor = this.form.color.get();
            float r = color.r * formColor.r;
            float g = color.g * formColor.g;
            float b = color.b * formColor.b;
            float a = color.a * formColor.a;

            /* The colour modifiers: the opacity goes to the colour, the effects are drawn as passes of the form */
            ColorPassPlan formPlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);

            a = formPlan.alphaOfForm(a);

            ColorBounds bounds = VanillaFormColorPass.CUBE;
            ColorPassPlan plan = VanillaFormColorPass.effectsOf(formPlan, bounds);
            Color tint = new Color().set(r, g, b, a);
            GlintTable glint = picking ? null : GlintModifierPlans.tableOf(this.form);
            float opacity = a;

            BBSModClient.getTextures().bindTexture(texture);

            /* The stack is copied so a soft draw, replayed later, does not see what the caller does to it. */
            MatrixStack drawStack = new MatrixStack();

            drawStack.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
            drawStack.peek().getNormalMatrix().set(matrices.peek().getNormalMatrix());

            /* The Outline (Geometry): the silhouette of the image (not each step of the pixels), as the one of a billboard, in the middle plane of the extrusion */
            Texture image = BBSModClient.getTextures().getTexture(texture);
            float[] quadXY = this.imageQuad(image);
            float[] uvXY = {0F, 0F, 1F, 0F, 0F, 1F, 1F, 1F};

            Runnable draw = () ->
            {
                OutlineFlatPass.draw(this.form, formPlan, drawStack, quadXY, uvXY, image, true, light, opacity, ui || picking);
                this.drawEffects(plan, bounds, shader, data, drawStack, tint, light, overlay);
                this.drawGlint(glint, opacity, data, drawStack, BBSModClient.getTextures().getTexture(texture).id, light, overlay);
                OutlineFlatPass.glint(glint, this.form, drawStack, quadXY, uvXY, image, true, opacity, light, ui || picking);
            };

            /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader. */
            if (SoftFlatDraw.tryDeferPostComposite(a, this.form.noshadingOpacity.get(), ui, picking, true, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack),
                () ->
                {
                    OutlineFlatPass.draw(this.form, formPlan, drawStack, quadXY, uvXY, image, true, light, opacity, ui || picking);
                    this.drawEffects(plan, bounds, BBSShaders::getModel, data, drawStack, tint, light, overlay);
                }))
            {
                return;
            }

            /* A soft extruded form is drawn later, back to front, like any other soft form. */
            if (!SoftFlatDraw.tryDefer(a, ui, picking, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack), draw))
            {
                draw.run();
            }
            else if (BBSRendering.useIrisWorldEntityShader(true))
            {
            /* What is drawn after the pack composed the frame (the glint of a label) tests the depth of the scene, which a soft form did not write: the depth of the face and of its outline goes in
             * first, so what stands behind them is hidden (the colors are not touched) */
                SoftFlatDraw.deferPostComposite(ui, picking, true, () -> 1.0E30D, () -> VanillaFormColorPass.forcingNativePrograms(() ->
                {
                    RenderSystem.colorMask(false, false, false, false);
                    RenderSystem.depthMask(true);

                    try
                    {
                        OutlineFlatPass.drawDepth(this.form, drawStack, quadXY, uvXY, image, true, light, opacity, ui || picking);
                        this.drawEffects(ColorPassPlan.EMPTY, bounds, BBSShaders::getModel, data, drawStack, tint, light, overlay);
                    }
                    finally
                    {
                        RenderSystem.colorMask(true, true, true, true);
                        RenderSystem.depthMask(false);
                    }
                }));
            }
        }
    }

    /**
     * The corners of the image as the extrusion places them (top left, top right, bottom left, bottom right, x then y): centered, the long side one block
     * (see {@code TextureExtruder}); the image runs from 0 at the top to 1 at the bottom, as in a billboard.
     */
    private float[] imageQuad(Texture image)
    {
        float px = 0.5F;
        float py = 0.5F;

        if (image != null && image.width > image.height)
        {
            py = image.height / (float) image.width * 0.5F;
        }
        else if (image != null && image.height > image.width)
        {
            px = image.width / (float) image.height * 0.5F;
        }

        return new float[] {-px, py, px, py, -px, -py, px, -py};
    }

    /** The form once per pass of the colour effects; with none it is the one draw there always was. */
    private void drawEffects(ColorPassPlan plan, ColorBounds bounds, Supplier<ShaderProgram> shader, ModelVAO data, MatrixStack drawStack, Color tint, int light, int overlay)
    {
        VanillaFormColorPass.run(plan, bounds, drawStack, tint, light, (program, shade, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            this.drawModel(effect == null ? shader : () -> effect, data, drawStack, shade.r, shade.g, shade.b, shade.a, illumination, overlay);
        });
    }

    /** The glint of the modifier over the form: the geometry drawn again with the glint program, limited by the alpha of the image. */
    private void drawGlint(GlintTable glint, float opacity, ModelVAO data, MatrixStack drawStack, int maskTexture, int light, int overlay)
    {
        GlintModelPass.supportingFormUv(() -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, drawStack, maskTexture, light, (program, tint, illumination) ->
        {
            GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

            gameRenderer.getLightmapTextureManager().enable();
            ModelVAORenderer.render(program.get(), GlintModelPass.isFormUv() ? data.formUv() : data, drawStack, 1F, 1F, 1F, 1F, illumination, overlay);
            gameRenderer.getLightmapTextureManager().disable();
        }));
    }

    private void drawModel(Supplier<ShaderProgram> shader, ModelVAO data, MatrixStack matrices, float r, float g, float b, float a, int light, int overlay)
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        ModelVAORenderer.render(shader.get(), data, matrices, r, g, b, a, light, overlay);

        RenderSystem.disableBlend();

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
    }
}
