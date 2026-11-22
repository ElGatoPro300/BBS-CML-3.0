package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Collections;
import java.util.List;

public class LabelFormRenderer extends FormRenderer<LabelForm>
{
    private static final int LINE_HEIGHT = 12;

    public LabelFormRenderer(LabelForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int color = this.form.color.get().getARGBColor();
        String text = StringUtils.processColoredText(this.form.text.get());
        FontRenderer font = BBSModClient.getFonts().getFontRenderer(this.form.font.get());
        List<String> wrap = font.wrap(text, x2 - x1 - 4);

        int th = font.getHeight();
        int lineHeight = th + 4;
        int h = th + (wrap.size() - 1) * lineHeight;
        int y = (y2 + y1) / 2 - h / 2;

        for (String s : wrap)
        {
            context.batcher.textShadow(font, s, x1 + 2, y, color);

            y += lineHeight;
        }
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        context.stack.push();

        if (this.form.billboard.get())
        {
            Matrix4f modelMatrix = context.stack.peek().getPositionMatrix();
            Vector3f scale = Vectors.TEMP_3F;

            modelMatrix.getScale(scale);

            modelMatrix.m00(1).m01(0).m02(0);
            modelMatrix.m10(0).m11(1).m12(0);
            modelMatrix.m20(0).m21(0).m22(1);

            modelMatrix.scale(scale);

            context.stack.peek().getNormalMatrix().identity();
        }

        TextRenderer renderer = BBSModClient.getFonts().getTextRenderer(this.form.font.get());
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        float scale = 1F / 16F;
        int light = context.light;

        MatrixStackUtils.scaleStack(context.stack, scale, -scale, scale);

        RenderSystem.disableCull();

        try
        {
            if (context.isPicking())
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.setupTarget(context, BBSShaders.getPickerModelsProgram());
                    RenderSystem.setShader(BBSShaders::getPickerModelsProgram);
                });

                light = 0;
            }

            this.renderText(context, consumers, renderer, light);
        }
        finally
        {
            CustomVertexConsumerProvider.clearRunnables();
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            context.stack.pop();
        }
    }

    private void renderText(FormRenderingContext context, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light)
    {
        String content = StringUtils.processColoredText(this.form.text.get());
        List<String> lines = this.resolveLines(renderer, content);
        boolean multiline = lines.size() > 1;

        int w = 0;

        for (String line : lines)
        {
            w = Math.max(renderer.getWidth(line) - 1, w);
        }

        int h = (renderer.fontHeight - 2) + (lines.size() - 1) * LINE_HEIGHT;
        int x = (int) (-w * this.form.anchorX.get());
        int y = (int) (-h * this.form.anchorY.get());

        Color shadowColor = this.form.shadowColor.get().copy();
        Color textColor = this.form.color.get().copy();

        shadowColor.mul(context.color);
        textColor.mul(context.color);

        if (shadowColor.a > 0F)
        {
            context.stack.push();
            context.stack.translate(0F, 0F, -0.1F);
            this.drawLines(
                context, consumers, renderer, lines, multiline, w,
                x + this.form.shadowX.get(), y + this.form.shadowY.get(),
                shadowColor.getARGBColor(), light
            );
            context.stack.pop();
        }

        this.drawLines(context, consumers, renderer, lines, multiline, w, x, y, textColor.getARGBColor(), light);

        RenderSystem.enableDepthTest();
        consumers.draw();

        this.renderBackground(context, x, y, w, h);
    }

    private List<String> resolveLines(TextRenderer renderer, String content)
    {
        int max = this.form.max.get();

        if (max <= 10)
        {
            return Collections.singletonList(content);
        }

        List<String> lines = FontRenderer.wrap(renderer, content, max);

        if (lines.size() <= 1)
        {
            return Collections.singletonList(content);
        }

        for (int i = 0; i < lines.size(); i++)
        {
            lines.set(i, lines.get(i).trim());
        }

        return lines;
    }

    private void drawLines(
        FormRenderingContext context,
        CustomVertexConsumerProvider consumers,
        TextRenderer renderer,
        List<String> lines,
        boolean multiline,
        int maxWidth,
        float baseX,
        float baseY,
        int argb,
        int light
    )
    {
        boolean anchorLines = multiline && this.form.anchorLines.get();
        float anchorX = this.form.anchorX.get();
        float lineY = baseY;

        for (String line : lines)
        {
            float lineX = baseX + (anchorLines ? (int) ((maxWidth - renderer.getWidth(line)) * anchorX) : 0);

            renderer.draw(
                line,
                lineX,
                lineY,
                argb, false,
                context.stack.peek().getPositionMatrix(),
                consumers,
                TextRenderer.TextLayerType.NORMAL,
                0,
                light
            );

            lineY += LINE_HEIGHT;
        }
    }

    private void renderBackground(FormRenderingContext context, int x, int y, int w, int h)
    {
        float offset = this.form.offset.get();
        Color color = this.form.background.get().copy();

        color.mul(context.color);

        if (color.a <= 0F)
        {
            return;
        }

        context.stack.push();
        context.stack.translate(0F, 0F, -0.2F);

        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        Draw.fillQuad(
            builder, context.stack,
            x + w + offset, y - offset, 0F,
            x - offset, y - offset, 0F,
            x - offset, y + h + offset, 0F,
            x + w + offset, y + h + offset, 0F,
            color.r, color.g, color.b, color.a
        );

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.stack.pop();
    }
}
