package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.TextColorPass;
import mchorse.bbs_mod.effects.color.render.TextPassState;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintVanillaPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGlow;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextPass;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class LabelFormRenderer extends FormRenderer<LabelForm>
{
    public static void fillQuad(BufferBuilder builder, MatrixStack stack, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float x4, float y4, float z4, float r, float g, float b, float a)
    {
        Matrix4f matrix4f = stack.peek().getPositionMatrix();

        /* 1 - BR, 2 - BL, 3 - TL, 4 - TR */
        builder.vertex(matrix4f, x1, y1, z1).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x2, y2, z2).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x3, y3, z3).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x1, y1, z1).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x3, y3, z3).color(r, g, b, a).texture(0F, 0F);
        builder.vertex(matrix4f, x4, y4, z4).color(r, g, b, a).texture(0F, 0F);
    }

    private static final float SCALE = 1F / 16F;

    /** Draws and flushes the text; a redraw (glow, luminous paint) is the text alone, in the colour it is given. */
    private interface TextDraw
    {
        void draw(boolean redraw, int color);
    }

    public LabelFormRenderer(LabelForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        int color = this.form.color.get().getARGBColor();
        String text = StringUtils.processColoredText(this.form.text.get());
        List<String> wrap = context.batcher.getFont().wrap(text, x2 - x1 - 4);

        int th = context.batcher.getFont().getHeight();
        int lineHeight = th + 4;
        int h = th + (wrap.size() - 1) * lineHeight;
        int y = (y2 + y1) / 2 - h / 2;

        for (String s : wrap)
        {
            context.batcher.textShadow(s, x1 + 2, y, color);

            y += lineHeight;
        }
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        context.stack.push();

        if (this.form.billboard.get())
        {
            MatrixStackUtils.billboard(context.stack);
        }

        TextRenderer renderer = MinecraftClient.getInstance().textRenderer;
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        float scale = SCALE;
        int light = context.light;
        /* Where the masks of the colour modifiers are measured: the form before its pixels are scaled to blocks */
        MatrixStack root = context.isPicking() ? null : SoftFlatDraw.copyOf(context.stack);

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

            if (this.form.max.get() <= 10)
            {
                this.renderString(context, root, consumers, renderer, light);
            }
            else
            {
                this.renderLimitedString(context, root, consumers, renderer, light);
            }
        }
        finally
        {
            CustomVertexConsumerProvider.clearRunnables();
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();

        context.stack.pop();
    }

    /**
     * Draws the text with the colour modifiers of the form: the opacity went to the colours, the effects that run in the
     * draw (tint, paint, grade, with their masks) change the shader of the text layers.
     *
     * @param draw draws the text and flushes it, as the text is drawn while the effects are set
     */
    private void drawText(FormRenderingContext context, MatrixStack root, int x, int y, int w, int h, Color color, int light, TextDraw draw)
    {
        if (root == null)
        {
            draw.draw(false, color.getARGBColor());

            return;
        }

        ColorBounds bounds = TextColorPass.bounds(SCALE, x, y, w, h);

        TextColorPass.run(ColorModifierPlans.planOf(this.form), bounds, root, color, light, (program, tint, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);
            boolean redraw = effect != null && effect != BBSShaders.getTextModel();

            if (!redraw)
            {
                if (effect != null)
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((layer) -> RenderSystem.setShader(() -> effect));
                }

                draw.draw(false, color.getARGBColor());

                return;
            }

            /* A redraw takes its colour from the modulator (it can be brighter than a vertex colour holds) and keeps the glyphs white */
            Runnable state = TextPassState.capture();
            int white = ((int) (MathUtils.clamp(tint.a, 0F, 1F) * 255F) << 24) | 0xFFFFFF;

            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                state.run();
                RenderSystem.setShader(() -> effect);
            });
            RenderSystem.setShaderColor(tint.r, tint.g, tint.b, 1F);

            try
            {
                draw.draw(true, white);
            }
            finally
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
        });
    }

    /** The colour modifiers of the form: the opacity reaches the text, its shadow and its background. */
    private float alpha(FormRenderingContext context, float alpha)
    {
        return context.isPicking() ? alpha : ColorModifierPlans.planOf(this.form).alphaOfForm(alpha);
    }

    private void renderString(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light)
    {
        String content = StringUtils.processColoredText(this.form.text.get());
        float transition = context.getTransition();
        int w = renderer.getWidth(content) - 1;
        int h = renderer.fontHeight - 2;
        int x = (int) (-w * this.form.anchorX.get());
        int y = (int) (-h * this.form.anchorY.get());

        Color shadowColor = this.form.shadowColor.get().copy();
        Color color = this.form.color.get().copy();

        color.mul(context.color);

        color.a = this.alpha(context, color.a);
        shadowColor.mul(context.color);
        shadowColor.a = this.alpha(context, shadowColor.a);

        this.drawText(context, root, x, y, w, h, color, light, (redraw, argb) ->
        {
            if (!redraw)
            {
                this.drawOutline(context, root, consumers, renderer, light, color.a, List.of(new OutlineLine(content, x, y)), x, y, w, h);
            }

            if (!redraw && shadowColor.a > 0)
            {
                context.stack.push();
                context.stack.translate(0F, 0F, -0.1F);
                renderer.draw(
                    content,
                    x + this.form.shadowX.get(),
                    y + this.form.shadowY.get(),
                    shadowColor.getARGBColor(), false,
                    context.stack.peek().getPositionMatrix(),
                    consumers,
                    TextRenderer.TextLayerType.NORMAL,
                    0,
                    light
                );
                context.stack.pop();
            }

            renderer.draw(
                content,
                x,
                y,
                argb, false,
                context.stack.peek().getPositionMatrix(),
                consumers,
                TextRenderer.TextLayerType.NORMAL,
                0,
                light
            );

            RenderSystem.enableDepthTest();

            consumers.draw();
        });

        this.drawGlint(context, consumers, color.a, light, () -> renderer.draw(
            content,
            x,
            y,
            0xFFFFFFFF, false,
            context.stack.peek().getPositionMatrix(),
            consumers,
            TextRenderer.TextLayerType.NORMAL,
            0,
            light
        ));

        this.renderShadow(context, x, y, w, h);
    }

    /** A line of the text and where it starts, in pixels of the font. */
    private record OutlineLine(String text, int x, int y)
    {}

    /**
     * The Outline (Geometry) of the text: the text drawn again in the color of the outline, shifted around its place and behind it (see
     * {@link OutlineTextPass}). Before the shadow and the text, which are drawn over it.
     */
    private void drawOutline(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light, float opacity, List<OutlineLine> lines, int x, int y, int w, int h)
    {
        OutlineTextPass.Copy copy = (dx, dy, depth, argb, lineLight) ->
        {
            context.stack.push();
            context.stack.translate(0F, 0F, -depth);

            for (OutlineLine line : lines)
            {
                renderer.draw(line.text(), line.x() + dx, line.y() + dy, argb, false, context.stack.peek().getPositionMatrix(), consumers, TextRenderer.TextLayerType.NORMAL, 0, lineLight);
            }

            context.stack.pop();
        };
        Runnable flush = () ->
        {
            /* Strict: where copies of a layer overlap only the first is drawn, so a translucent outline is not darker there */
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LESS);
            consumers.draw();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        };

        OutlineTextPass.draw(this.form, opacity, context.isPicking(), light, copy, flush);

        if (root == null || context.isPicking())
        {
            return;
        }

        /* The glow of the layers (their own and the one of a color modifier): the box of the text grown by the widest layer */
        int grow = (int) Math.ceil(OutlineTextPass.widest(this.form));
        ColorBounds bounds = TextColorPass.bounds(SCALE, x - grow, y - grow, w + grow * 2, h + grow * 2);
        ColorPassPlan plan = VanillaFormColorPass.glowEffectsOf(ColorModifierPlans.planOf(this.form), bounds);

        OutlineTextGlow.glow(this.form, plan, opacity, false, bounds, root, copy, (program, tint, copies) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            if (effect == null)
            {
                return;
            }

            /* The copies of a glow are drawn over the outline with the state of the pass, and where they overlap only the first adds its light (depth is written) */
            Runnable state = TextPassState.capture();
            boolean capture = FlatQuadGlow.isCapturing();
            Consumer<RenderLayer> previous = CustomVertexConsumerProvider.getHijack();

            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                state.run();

                if (!capture)
                {
                    RenderSystem.depthMask(true);
                    RenderSystem.depthFunc(GL11.GL_LESS);
                }

                RenderSystem.setShader(() -> effect);
            });
            RenderSystem.setShaderColor(tint.r, tint.g, tint.b, 1F);

            try
            {
                copies.run();
            }
            finally
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

                if (previous == null)
                {
                    CustomVertexConsumerProvider.clearRunnables();
                }
                else
                {
                    CustomVertexConsumerProvider.hijackVertexFormat(previous);
                }
            }
        }, flush);
    }

    /**
     * The glint of the modifier over the text: the main text drawn again as the glint layer alone (not its shadow text
     * nor its plate). The glyph quads write depth only where the text shader keeps a pixel, so the glint lands on the
     * letters.
     */
    private void drawGlint(FormRenderingContext context, CustomVertexConsumerProvider consumers, float opacity, int light, Runnable text)
    {
        if (context.isPicking())
        {
            return;
        }

        GlintVanillaPass.render(GlintModifierPlans.tableOf(this.form), opacity, GlintFamily.ITEM, false, () ->
        {
            text.run();
            RenderSystem.enableDepthTest();
            consumers.draw();
        });
    }

    private void renderLimitedString(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light)
    {
        float transition = context.getTransition();
        int w = 0;
        int h = renderer.fontHeight - 2;
        String content = StringUtils.processColoredText(this.form.text.get());
        List<String> lines = FontRenderer.wrap(renderer, content, this.form.max.get());

        if (lines.size() <= 1)
        {
            this.renderString(context, root, consumers, renderer, light);

            return;
        }

        for (int i = 0; i < lines.size(); i++)
        {
            lines.set(i, lines.get(i).trim());
        }

        for (String line : lines)
        {
            w = Math.max(renderer.getWidth(line) - 1, w);
            h += 12;
        }

        h -= 12;

        int x = (int) (-w * this.form.anchorX.get());
        int y = (int) (-h * this.form.anchorY.get());
        int width = w;
        int height = h;

        Color shadowColor = this.form.shadowColor.get().copy();

        shadowColor.mul(context.color);

        shadowColor.a = this.alpha(context, shadowColor.a);

        Color cColor = this.form.color.get();

        cColor.mul(context.color);

        cColor.a = this.alpha(context, cColor.a);

        this.drawText(context, root, x, y, width, h, cColor, light, (redraw, argb) ->
        {
            int y2 = y;

            if (!redraw)
            {
                List<OutlineLine> outlined = new ArrayList<>();
                int y3 = y;

                for (String line : lines)
                {
                    outlined.add(new OutlineLine(line, x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0), y3));
                    y3 += 12;
                }

                this.drawOutline(context, root, consumers, renderer, light, cColor.a, outlined, x, y, width, height);
            }

            if (!redraw && shadowColor.a > 0)
            {
                context.stack.push();
                context.stack.translate(0F, 0F, -0.1F);

                for (String line : lines)
                {
                    int x2 = x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0);

                    renderer.draw(
                        line,
                        x2 + this.form.shadowX.get(),
                        y2 + this.form.shadowY.get(),
                        shadowColor.getARGBColor(), false,
                        context.stack.peek().getPositionMatrix(),
                        consumers,
                        TextRenderer.TextLayerType.NORMAL,
                        0,
                        light
                    );

                    y2 += 12;
                }

                context.stack.pop();

                y2 = y;
            }

            for (String line : lines)
            {
                int x2 = x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0);

                renderer.draw(
                    line,
                    x2,
                    y2,
                    argb, false,
                    context.stack.peek().getPositionMatrix(),
                    consumers,
                    TextRenderer.TextLayerType.NORMAL,
                    0,
                    light
                );

                y2 += 12;
            }

            consumers.draw();

            RenderSystem.enableDepthTest();
        });

        this.drawGlint(context, consumers, cColor.a, light, () ->
        {
            int y2 = y;

            for (String line : lines)
            {
                int x2 = x + (this.form.anchorLines.get() ? (int) ((width - renderer.getWidth(line)) * this.form.anchorX.get()) : 0);

                renderer.draw(
                    line,
                    x2,
                    y2,
                    0xFFFFFFFF, false,
                    context.stack.peek().getPositionMatrix(),
                    consumers,
                    TextRenderer.TextLayerType.NORMAL,
                    0,
                    light
                );

                y2 += 12;
            }
        });

        this.renderShadow(context, x, y, w, h);
    }

    private void renderShadow(FormRenderingContext context, int x, int y, int w, int h)
    {
        float offset = this.form.offset.get();
        Color color = this.form.background.get().copy();

        color.mul(context.color);

        color.a = this.alpha(context, color.a);

        if (color.a <= 0)
        {
            return;
        }

        context.stack.push();
        context.stack.translate(0, 0, -0.2F);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        fillQuad(
            builder, context.stack,
            x + w + offset, y - offset, 0,
            x - offset, y - offset, 0,
            x - offset, y + h + offset, 0,
            x + w + offset, y + h + offset, 0,
            color.r, color.g, color.b, color.a
        );

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(builder.end());
        context.stack.pop();
    }
}
