package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftOwnerStamp;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.TextColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.renderers.label.LabelGlowPass;
import mchorse.bbs_mod.forms.renderers.label.LabelLayers;
import mchorse.bbs_mod.forms.renderers.label.LabelOutlinePass;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineAfterComposite;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.text.render.FontMetrics;
import mchorse.bbs_mod.text.render.ITextArt;
import mchorse.bbs_mod.text.render.PlainTextArt;
import mchorse.bbs_mod.text.render.StyledTextArt;
import mchorse.bbs_mod.text.style.StyledText;
import mchorse.bbs_mod.text.style.TextBox;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.text.style.TextLayout;
import mchorse.bbs_mod.text.style.TextMotion;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleFields;
import mchorse.bbs_mod.text.style.TextTime;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * FormRenderer orchestrator for {@link LabelForm}: handles soft deferral, shell routing,
 * line layout, and delegates glow/outline/glint passes to {@link LabelGlowPass} and {@link LabelOutlinePass}.
 */
public class LabelFormRenderer extends FormRenderer<LabelForm>
{
    private static final int LINE_HEIGHT = 12;
    /** A label is not wrapped with less than this. */
    private static final int LEAST_WIDTH = 10;
    private static final float NAMETAG_OFFSET_Y = -0.5F;
    private static final float NAMETAG_ALPHA = 0.125F;
    /** How far behind the letters the rest is, in pixels of the font. */
    private static final Identifier WHITE = Identifier.ofVanilla("textures/misc/white.png");
    /** What the program leaves out of an image is under this, as the one of the game does. */
    private static final float LEAST_ALPHA = 0.1F;
    private static final float SHADOW_DEPTH = -0.1F;
    private static final float OUTLINE_DEPTH = -0.05F;
    private static final float BACKGROUND_DEPTH = -0.2F;

    private final LabelOutlinePass outlinePass = new LabelOutlinePass();
    private final FontMetrics metrics = new FontMetrics();
    private Set<FlatShellRoutes.Key> routed = Set.of();
    private FlatShellRoutes.Key onlyShell;
    /** Around what was drawn last, in the space of the root of the form. */
    private ColorBounds drawn = VanillaFormColorPass.CUBE;

    /** The letters in their place, and the box around them, in pixels of the font. */
    private record Layout(ITextArt art, int x, int y, int w, int h)
    {}

    public LabelFormRenderer(LabelForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        this.form.link.update(BBSMod.getTextStyles());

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
    protected boolean facesCamera()
    {
        return this.form.billboard.get();
    }

    @Override
    public int averageColor()
    {
        return this.form.color.get().getRGBColor();
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        DrawnParts.add(out, bone, this.drawn, root);
    }

    @Override
    public int faceCount()
    {
        /* The letters, their shadow and the background */
        return this.form.text.get().length() * 2 + 1;
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        int color = context.color;
        Matrix4f undeformed = context.getUndeformed();

        this.form.link.update(BBSMod.getTextStyles());

        context.stack.push();

        try
        {
            if (this.isCrouchingNametag(context))
            {
                /* Offset before billboard and font scale, so it stays in the input space */
                context.stack.translate(0F, NAMETAG_OFFSET_Y, 0F);

                if (!context.isPicking())
                {
                    context.color = Colors.mulA(color, NAMETAG_ALPHA);
                }
            }

            if (this.form.billboard.get())
            {
                context.faceCamera();
            }

            Set<FlatShellRoutes.Key> routes = this.routeShells(context);

            if (this.deferSoft(context, routes))
            {
                return;
            }

            this.withRoutes(routes, null, () -> this.drawLabel(context));
        }
        finally
        {
            context.color = color;
            context.undeform(undeformed);
            context.stack.pop();
        }
    }

    private boolean isCrouchingNametag(FormRenderingContext context)
    {
        return this.form.nametag.get() && context.entity != null && context.entity.isSneaking();
    }

    private void withRoutes(Set<FlatShellRoutes.Key> routes, FlatShellRoutes.Key only, Runnable draw)
    {
        Set<FlatShellRoutes.Key> previous = this.routed;
        FlatShellRoutes.Key previousOnly = this.onlyShell;

        this.routed = routes;
        this.onlyShell = only;

        try
        {
            draw.run();
        }
        finally
        {
            this.routed = previous;
            this.onlyShell = previousOnly;
        }
    }

    private Set<FlatShellRoutes.Key> routeShells(FormRenderingContext context)
    {
        Set<FlatShellRoutes.Key> routes = new HashSet<>();

        if (context.isPicking() || context.ui || BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing())
        {
            return routes;
        }

        OutlineGeometryTable table = OutlineGeometryModifiers.wholeTableOf(this.form);

        if (table == null || table.isEmpty())
        {
            return routes;
        }

        Color probe = this.form.color.get().copy();

        probe.mul(context.color);

        float alpha = this.alpha(context, probe.a);
        ColorPassPlan wholePlan = ColorModifierPlans.planOf(this.form);

        ShellGroupPasses.eachByMembership(this.form, wholePlan, ShellGroupPasses.formOpacityOf(wholePlan, alpha), alpha, GlintModifierPlans.tableOf(this.form), (pass) ->
        {
            float opacity = pass.opacity();

            if (opacity <= 0F || opacity >= 0.999F || alpha < 0.999F)
            {
                return;
            }

            FlatShellRoutes.Key key = FlatShellRoutes.Key.of(pass);
            MatrixStack kept = SoftFlatDraw.copyOf(context.stack);
            FormRenderingContext copy = this.copyOf(context, kept, context.light);
            Runnable run = () -> this.withRoutes(Set.of(), key, () -> this.replay(kept, copy));

            if (BBSModClient.getSoftTransparency().getGate().shouldDefer(opacity, false, false)
                && SoftFlatDraw.tryDefer(opacity, false, false, false, () -> this.faceDistanceSq(kept), run))
            {
                routes.add(key);
            }
        });

        return routes;
    }

    private boolean deferSoft(FormRenderingContext context, Set<FlatShellRoutes.Key> routes)
    {
        if (context.isPicking())
        {
            return false;
        }

        Color probe = this.form.color.get().copy();

        probe.mul(context.color);

        float alpha = this.alpha(context, probe.a);
        MatrixStack kept = SoftFlatDraw.copyOf(context.stack);
        FormRenderingContext copy = this.copyOf(context, kept, context.light);
        Runnable draw = () -> this.withRoutes(routes, null, () -> this.replay(kept, copy));

        if (SoftFlatDraw.tryDeferPostComposite(alpha, this.form.noshadingOpacity.get(), context.ui, false, false, false, () -> this.faceDistanceSq(kept),
            () -> VanillaFormColorPass.forcingNativePrograms(() -> OutlineAfterComposite.run(() -> this.withRoutes(routes, null, () -> this.replay(kept, copy))))))
        {
            this.foresee(kept, copy);

            return true;
        }

        boolean deferred = SoftFlatDraw.tryDefer(alpha, context.ui, false, false, () -> this.faceDistanceSq(kept), draw);

        if (deferred)
        {
            this.foresee(kept, copy);
        }

        return deferred;
    }

    private double faceDistanceSq(MatrixStack kept)
    {
        TextRenderer renderer = BBSModClient.getFonts().getTextRenderer(this.form.font.get());
        Layout styled = this.form.style.sample().isPlain() ? null : this.layOut(renderer);
        int w = styled == null ? renderer.getWidth(StringUtils.processColoredText(this.form.text.get())) - 1 : styled.w();
        int h = styled == null ? renderer.fontHeight - 2 : styled.h();
        float x = styled == null ? -w * this.form.anchorX.get() : styled.x();
        float y = styled == null ? -h * this.form.anchorY.get() : styled.y();
        Vector3f middle = new Vector3f((x + w * 0.5F) * LabelGlowPass.SCALE, -(y + h * 0.5F) * LabelGlowPass.SCALE, 0F);
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(SoftFlatDraw.seen(kept, middle));
        Vector3f p1 = eye.transformPosition(new Vector3f(x * LabelGlowPass.SCALE, -y * LabelGlowPass.SCALE, 0F));
        Vector3f p2 = eye.transformPosition(new Vector3f((x + w) * LabelGlowPass.SCALE, -y * LabelGlowPass.SCALE, 0F));
        Vector3f p3 = eye.transformPosition(new Vector3f(x * LabelGlowPass.SCALE, -(y + h) * LabelGlowPass.SCALE, 0F));

        return SoftOwnerStamp.sortDistance(SoftSortKey.faceDistanceSq(
            new double[] {p1.x, p1.y, p1.z},
            new double[] {p2.x - p1.x, p2.y - p1.y, p2.z - p1.z},
            new double[] {p3.x - p1.x, p3.y - p1.y, p3.z - p1.z},
            new double[] {0D, 0D, 0D},
            new double[] {0D, 0D, -1D},
            0.05D
        ));
    }

    private FormRenderingContext copyOf(FormRenderingContext context, MatrixStack stack, int light)
    {
        FormRenderingContext copy = new FormRenderingContext().set(context.type, null, stack, light, context.overlay, context.transition);

        copy.ui = context.ui;
        copy.color = context.color;

        return copy;
    }

    private void replay(MatrixStack stack, FormRenderingContext context)
    {
        stack.push();

        try
        {
            this.drawLabel(context);
        }
        finally
        {
            stack.pop();
        }
    }

    private void drawLabel(FormRenderingContext context)
    {
        TextRenderer renderer = BBSModClient.getFonts().getTextRenderer(this.form.font.get());
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        int light = context.light;
        MatrixStack root = context.isPicking() ? null : SoftFlatDraw.copyOf(context.stack);

        MatrixStackUtils.scaleStack(context.stack, LabelGlowPass.SCALE, -LabelGlowPass.SCALE, LabelGlowPass.SCALE);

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

            this.renderText(context, root, consumers, renderer, light);
        }
        finally
        {
            CustomVertexConsumerProvider.clearRunnables();
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        }
    }

    private float alpha(FormRenderingContext context, float alpha)
    {
        return context.isPicking() ? alpha : ColorElementPlans.bodyOf(ColorModifierPlans.planOf(this.form)).alphaOfForm(alpha);
    }

    private void renderText(FormRenderingContext context, MatrixStack root, CustomVertexConsumerProvider consumers, TextRenderer renderer, int light)
    {
        Layout layout = this.layOut(renderer);
        ITextArt art = layout.art();
        int x = layout.x();
        int y = layout.y();
        int width = layout.w();
        int height = layout.h();

        Color shadowColor = this.form.shadowColor.get().copy();
        Color textColor = this.form.color.get().copy();

        StyledTextArt styled = art instanceof StyledTextArt letters ? letters : null;
        Color gradient = styled == null ? textColor : this.gradientOf(context, styled);

        shadowColor.mul(context.color);
        shadowColor.a = this.alpha(context, shadowColor.a);
        textColor.mul(context.color);
        textColor.a = this.alpha(context, textColor.a);

        /* A soft edge has to be over the background when it is mixed with it */
        if (styled != null && this.onlyShell == null)
        {
            this.renderBackground(context, layout);
        }

        LabelGlowPass.drawText(this.form, root, x, y, width, height, textColor, light, (redraw, argb) ->
        {
            if (!redraw)
            {
                this.outlinePass.drawOutline(this.form, context, root, consumers, art, light, textColor.a, x, y, width, height, this.routed, this.onlyShell);
            }

            if (this.onlyShell != null)
            {
                return;
            }

            if (!redraw && styled != null)
            {
                this.drawLayers(context, consumers, styled, light, false);
            }
            else if (!redraw && shadowColor.a > 0F)
            {
                context.stack.push();
                context.stack.translate(0F, 0F, SHADOW_DEPTH);
                this.drawArt(context, consumers, art, this.form.shadowX.get(), this.form.shadowY.get(), shadowColor.getARGBColor(), light);
                context.stack.pop();
            }

            if (!redraw && (styled == null || !styled.getStyle().get(TextStyleFields.STROKE_ROUND)))
            {
                Color outlineColor = this.form.outlineColor.get().copy();

                outlineColor.mul(context.color);
                outlineColor.a = this.alpha(context, outlineColor.a * this.form.color.get().a);
                this.drawOutline(context, consumers, art, outlineColor.getARGBColor(), light);
            }

            if (redraw || styled == null)
            {
                this.drawArt(context, consumers, art, 0F, 0F, argb, light);
            }
            else
            {
                styled.drawFill(argb, gradient.getARGBColor(), context.stack.peek().getPositionMatrix(), consumers, light);
            }

            RenderSystem.enableDepthTest();
            consumers.draw();
        });

        if (this.onlyShell == null)
        {
            this.outlinePass.drawGlint(this.form, context, root, consumers, art, textColor.a, light);

            if (styled == null)
            {
                this.renderBackground(context, layout);
            }
        }
    }

    private Color gradientOf(FormRenderingContext context, StyledTextArt art)
    {
        Color color = art.getStyle().get(TextStyleFields.GRADIENT_COLOR).copy();

        color.mul(context.color);
        color.a = this.alpha(context, color.a);

        return color;
    }

    /** The strokes and the shadows of a label with a style, each one a bit in front of the one before it. */
    private void drawLayers(FormRenderingContext context, CustomVertexConsumerProvider consumers, StyledTextArt art, int light, boolean trace)
    {
        List<TextLayer> layers = LabelLayers.of(this.form).layers();
        float step = (OUTLINE_DEPTH - SHADOW_DEPTH) / (layers.size() + 1);

        for (int i = 0; i < layers.size(); i++)
        {
            TextLayer layer = layers.get(i);
            Color color = layer.color().copy();

            color.mul(context.color);
            color.a = this.alpha(context, color.a * this.form.color.get().a);
            context.stack.push();
            context.stack.translate(0F, 0F, SHADOW_DEPTH + step * i);
            art.drawLayer(0F, 0F, layer, trace ? Colors.WHITE : color.getARGBColor(), context.stack.peek().getPositionMatrix(), consumers, light);
            context.stack.pop();
        }
    }

    private Layout layOut(TextRenderer renderer)
    {
        TextStyle style = this.form.style.sample();
        String text = this.form.text.get();

        if (!style.isPlain() || (this.form.max.get() <= LEAST_WIDTH && text.indexOf('\n') >= 0))
        {
            return this.layOutStyled(style, text);
        }

        List<String> rawLines = this.resolveLines(renderer, StringUtils.processColoredText(this.form.text.get()));
        int w = 0;

        for (String line : rawLines)
        {
            w = Math.max(renderer.getWidth(line) - 1, w);
        }

        int h = (renderer.fontHeight - 2) + (rawLines.size() - 1) * LINE_HEIGHT;
        int x = (int) (-w * this.form.anchorX.get());
        int y = (int) (-h * this.form.anchorY.get());

        this.drawn = TextColorPass.bounds(LabelGlowPass.SCALE, x, y, w, h);

        return new Layout(new PlainTextArt(renderer, this.buildLayoutLines(renderer, rawLines, rawLines.size() > 1, w, x, y)), x, y, w, h);
    }

    private Layout layOutStyled(TextStyle style, String text)
    {
        int max = this.form.max.get();
        float align = this.form.anchorLines.get() ? this.form.anchorX.get() : 0F;
        TextLayout layout = StyledText.layout(StyledText.letters(text, this.form.font.get(), style), style, max <= LEAST_WIDTH ? 0F : max, style.get(TextStyleFields.LEADING), align, this.metrics);
        /* The advance of the last letter has a pixel of space after it */
        float w = Math.max(0F, layout.getWidth() - style.get(TextStyleFields.SIZE));
        float x = -w * this.form.anchorX.get();
        float y = -layout.getHeight() * this.form.anchorY.get();
        int left = (int) Math.floor(x);
        int top = (int) Math.floor(y);
        int width = (int) Math.ceil(x + w) - left;
        int height = (int) Math.ceil(y + layout.getHeight()) - top;

        this.drawn = TextColorPass.bounds(LabelGlowPass.SCALE, left, top, width, height);

        return new Layout(new StyledTextArt(layout, style, TextMotion.of(layout, style, TextTime.of(style)), x, y), left, top, width, height);
    }

    /** The label waits in a queue: what is stuck to it can ask where its letters and its background are. */
    private void foresee(MatrixStack stack, FormRenderingContext context)
    {
        TextRenderer renderer = BBSModClient.getFonts().getTextRenderer(this.form.font.get());
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        /* Its size is asked about before the rest */
        Layout layout = this.layOut(renderer);

        consumers.foresee(() ->
        {
            stack.push();

            try
            {
                MatrixStackUtils.scaleStack(stack, LabelGlowPass.SCALE, -LabelGlowPass.SCALE, LabelGlowPass.SCALE);
                this.trace(context, consumers, layout);
            }
            finally
            {
                stack.pop();
            }
        });
    }

    private void trace(FormRenderingContext context, CustomVertexConsumerProvider consumers, Layout layout)
    {
        this.drawArt(context, consumers, layout.art(), 0F, 0F, Colors.WHITE, context.light);

        StyledTextArt styled = layout.art() instanceof StyledTextArt letters ? letters : null;

        if (styled != null)
        {
            this.drawLayers(context, consumers, styled, context.light, true);
        }
        else if (this.form.shadowColor.get().a > 0F)
        {
            context.stack.push();
            context.stack.translate(0F, 0F, SHADOW_DEPTH);
            this.drawArt(context, consumers, layout.art(), this.form.shadowX.get(), this.form.shadowY.get(), Colors.WHITE, context.light);
            context.stack.pop();
        }

        if (styled == null || !styled.getStyle().get(TextStyleFields.STROKE_ROUND))
        {
            this.drawOutline(context, consumers, layout.art(), Colors.WHITE, context.light);
        }

        if (this.form.background.get().a > 0F && consumers.getStream() != null)
        {
            context.stack.push();
            context.stack.translate(0F, 0F, BACKGROUND_DEPTH);
            this.writeBackground(consumers.getStream().wrap(DiscardingVertexConsumer.create()), context.stack.peek().getPositionMatrix(), layout, this.form.background.get(), false);
            context.stack.pop();
        }
    }

    private List<String> resolveLines(TextRenderer renderer, String content)
    {
        int max = this.form.max.get();

        if (max <= LEAST_WIDTH)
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

    private List<PlainTextArt.Line> buildLayoutLines(TextRenderer renderer, List<String> lines, boolean multiline, int width, int x, int y)
    {
        List<PlainTextArt.Line> out = new ArrayList<>(lines.size());
        boolean anchorLines = multiline && this.form.anchorLines.get();
        float anchorX = this.form.anchorX.get();
        int lineY = y;

        for (String line : lines)
        {
            int lineX = x + (anchorLines ? (int) ((width - renderer.getWidth(line)) * anchorX) : 0);

            out.add(new PlainTextArt.Line(line, lineX, lineY));
            lineY += LINE_HEIGHT;
        }

        return out;
    }

    /** The letters once at each side, behind them. */
    private void drawOutline(FormRenderingContext context, CustomVertexConsumerProvider consumers, ITextArt art, int argb, int light)
    {
        float width = this.form.outlineWidth.get();

        if (width <= 0F)
        {
            return;
        }

        context.stack.push();
        context.stack.translate(0F, 0F, OUTLINE_DEPTH);

        for (int i = 0; i < 9; i++)
        {
            if (i != 4)
            {
                this.drawArt(context, consumers, art, (i % 3 - 1) * width, (i / 3 - 1) * width, argb, light);
            }
        }

        context.stack.pop();
    }

    private void drawArt(FormRenderingContext context, CustomVertexConsumerProvider consumers, ITextArt art, float dx, float dy, int argb, int light)
    {
        art.draw(dx, dy, argb, context.stack.peek().getPositionMatrix(), consumers, light);
    }

    /** @param holed whether what it is written to has all that the vertices of an entity have, for the holes of a dissolve to be in one of them */
    private void writeBackground(VertexConsumer consumer, Matrix4f matrix, Layout layout, Color color, boolean holed)
    {
        float offset = this.form.offset.get();
        int x = layout.x();
        int y = layout.y();
        List<float[]> quads = layout.art() instanceof StyledTextArt styled
            ? styled.getBackground(x, y, x + layout.w(), y + layout.h(), 0F, 0F, styled.getStyle().get(TextStyleFields.SIZE), offset)
            : TextBox.of(x - offset, y - offset, x + layout.w() + offset, y + layout.h() + offset, 0F);

        for (float[] corners : quads)
        {
            this.writeQuad(consumer, matrix, corners, color, holed);
        }
    }

    private void writeQuad(VertexConsumer consumer, Matrix4f matrix, float[] corners, Color color, boolean holed)
    {
        for (int i = 0; i < corners.length; i += 2)
        {
            consumer.vertex(matrix, corners[i], corners[i + 1], 0F);
            consumer.color(color.r, color.g, color.b, color.a);

            if (holed)
            {
                consumer.texture(0F, 0F);
                consumer.overlay(OverlayTexture.DEFAULT_UV);
                consumer.light(LightmapTextureManager.MAX_LIGHT_COORDINATE);
                consumer.normal(0F, 0F, 1F);
            }
        }
    }

    private void renderBackground(FormRenderingContext context, Layout layout)
    {
        Color color = this.form.background.get().copy();

        color.mul(context.color);
        color.a = this.alpha(context, color.a);

        if (color.a <= 0F)
        {
            return;
        }

        context.stack.push();
        context.stack.translate(0F, 0F, BACKGROUND_DEPTH);

        GeometryStream stream = FormUtilsClient.getProvider().getStream();
        /* In the world of a shader pack it is the pack that draws a color */
        boolean packed = BBSRendering.isIrisShadersEnabled() && !context.ui;
        HoleBatch batch = stream != null && Holes.areSupportedBy(packed ? GameRenderer.getPositionColorProgram() : BBSShaders.getFlatImage()) ? new HoleBatch() : null;
        VertexFormat holed = packed ? PlacedFormats.of(VertexFormats.POSITION_COLOR) : VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, batch == null ? VertexFormats.POSITION_COLOR : holed);
        VertexConsumer consumer = stream == null ? builder : stream.wrap(builder, null, batch == null ? null : new HoleTarget(null, batch));

        this.writeBackground(consumer, context.stack.peek().getPositionMatrix(), layout, color, batch != null);

        if (stream != null)
        {
            stream.flush();
        }

        /* All of it can be gone when it dissolves */
        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            context.stack.pop();

            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();

        if (batch == null)
        {
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
        }
        else if (packed)
        {
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            batch.during(GameRenderer.getPositionColorProgram(), () -> BufferRenderer.drawWithGlobalProgram(built));
        }
        else
        {
            drawHoled(built, batch);
        }

        context.stack.pop();
    }

    /** A color is an image that is all white. The faintest one is seen too. */
    private static void drawHoled(BuiltBuffer built, HoleBatch batch)
    {
        ShaderProgram program = BBSShaders.getFlatImage();
        GlUniform least = program.getUniform("LeastAlpha");

        RenderSystem.setShaderTexture(0, WHITE);
        RenderSystem.setShader(BBSShaders::getFlatImage);
        least.set(0F);
        batch.during(program, () -> BufferRenderer.drawWithGlobalProgram(built));
        least.set(LEAST_ALPHA);
    }
}
