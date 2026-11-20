package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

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
        PoseStack stack = new PoseStack();

        stack.pushPose();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        this.applyTransforms(uiMatrix, context.getTransition());
        MatrixStackUtils.multiply(stack, uiMatrix);
        stack.translate(0F, 1F, 0F);
        stack.scale(1.5F, 1.5F, 4F);
        stack.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());

        /* Shading fix */
        stack.last().normal().getScale(Vectors.EMPTY_3F);
        stack.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        GlStateManager._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
        this.renderModel(BBSShaders::getModel,
            stack,
            OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, Colors.WHITE,
            context.getTransition(), true, false
        );
        GlStateManager._depthFunc(GL11.GL_ALWAYS);

        stack.popPose();
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        Supplier<GlProgram> shader = context.isPicking()
            ? BBSShaders::getPickerModelsProgram
            : (BBSRendering.useIrisWorldEntityShader(true) ? BBSRendering::getEntityTranslucentProgram : BBSShaders::getModel);

        if (context.captureAlbedo && !context.isPicking())
        {
            shader = BBSShaders::getModelCapture;
        }

        this.renderModel(shader, context.stack, context.overlay, context.light, context.color, context.getTransition(), context.ui, context.isPicking());
    }

    private void renderModel(Supplier<GlProgram> shader, PoseStack matrices, int overlay, int light, int overlayColor, float transition, boolean ui, boolean picking)
    {
        ColorEffects effects = this.form.colorEffects.get();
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

            /* The stack is copied so a soft draw, replayed later, does not see what the caller does to it. */
            PoseStack drawStack = new PoseStack();

            drawStack.last().pose().set(matrices.last().pose());
            drawStack.last().normal().set(matrices.last().normal());

            Runnable draw = () -> this.drawModel(shader, texture, data, drawStack, r, g, b, a, light, overlay, effects, picking);

            /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader. */
            if (SoftFlatDraw.tryDeferPostComposite(a, this.form.noshadingOpacity.get(), ui, picking, true, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack),
                () -> this.drawModel(BBSShaders::getModel, texture, data, drawStack, r, g, b, a, light, overlay, effects, picking)))
            {
                return;
            }

            /* A soft extruded form is drawn later, back to front, like any other soft form. */
            if (!SoftFlatDraw.tryDefer(a, ui, picking, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack), draw))
            {
                draw.run();
            }
        }
    }

    private void drawModel(Supplier<GlProgram> shader, Link texture, ModelVAO data, PoseStack matrices, float r, float g, float b, float a, int light, int overlay, ColorEffects effects, boolean picking)
    {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;

        BBSModClient.getTextures().bindTexture(texture);
        GlStateManager._enableBlend(0);
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);


        ModelSurfaceColorPass.render(effects, picking, matrices, shader, new Color(r, g, b, a), light,
            (selected, color, illumination) -> ModelVAORenderer.render(selected.get(), data, matrices, color.r, color.g, color.b, color.a, illumination, overlay));

        GlStateManager._disableBlend(0);

    }
}
