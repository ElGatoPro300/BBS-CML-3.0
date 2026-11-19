package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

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
        this.renderModel(BBSShaders.MODEL_KEY,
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

        ShaderProgramKey shader = this.getShader(context,
            shading ? ShaderProgramKeys.RENDERTYPE_ENTITY_TRANSLUCENT : ShaderProgramKeys.POSITION_TEX_COLOR,
            shading ? BBSShaders.PICKER_BILLBOARD_KEY : BBSShaders.PICKER_BILLBOARD_NO_SHADING_KEY
        );

        this.renderModel(shader, context.stack, context.overlay, context.light, context.color, context.getTransition(), context.ui, context.stencilMap != null);
    }

    private void renderModel(ShaderProgramKey shader, MatrixStack matrices, int overlay, int light, int overlayColor, float transition, boolean ui, boolean picking)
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
            MatrixStack drawStack = new MatrixStack();

            drawStack.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
            drawStack.peek().getNormalMatrix().set(matrices.peek().getNormalMatrix());

            Runnable draw = () -> this.drawModel(shader, texture, data, drawStack, r, g, b, a, light, overlay, effects, picking);

            /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader. */
            if (SoftFlatDraw.tryDeferPostComposite(a, this.form.noshadingOpacity.get(), ui, picking, true, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack),
                () -> this.drawModel(BBSShaders.MODEL_KEY, texture, data, drawStack, r, g, b, a, light, overlay, effects, picking)))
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

    private void drawModel(ShaderProgramKey shader, Link texture, ModelVAO data, MatrixStack matrices, float r, float g, float b, float a, int light, int overlay, ColorEffects effects, boolean picking)
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        BBSModClient.getTextures().bindTexture(texture);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        ModelSurfaceColorPass.render(effects, picking, matrices, shader, new Color(r, g, b, a), light,
            (selected, color, illumination) -> ModelVAORenderer.render(MinecraftClient.getInstance().getShaderLoader().getOrCreateProgram(selected), data, matrices, color.r, color.g, color.b, color.a, illumination, overlay));

        RenderSystem.disableBlend();

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
    }
}
