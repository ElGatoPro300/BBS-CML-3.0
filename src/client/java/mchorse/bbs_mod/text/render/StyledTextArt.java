package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.text.style.TextBox;
import mchorse.bbs_mod.text.style.TextCharStyle;
import mchorse.bbs_mod.text.style.TextGlyph;
import mchorse.bbs_mod.text.style.TextGradient;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.text.style.TextLayout;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleFields;

import net.minecraft.client.font.EmptyGlyphRenderer;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.Glyph;
import net.minecraft.client.font.GlyphRenderer;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Letters placed one by one by {@link TextLayout}. Each one is still a quad of the atlas of its font, so the layers and the packs treat it as text. */
public final class StyledTextArt implements ITextArt
{
    private final TextLayout layout;
    private final TextStyle style;
    private final float x;
    private final float y;
    private final List<Object> key;

    /** @param x where the left side of the text is, and {@code y} its top, in pixels of the font */
    public StyledTextArt(TextLayout layout, TextStyle style, float x, float y)
    {
        this.layout = layout;
        this.style = style;
        this.x = x;
        this.y = y;
        this.key = new ArrayList<>(layout.getGlyphs());
        this.key.add(x);
        this.key.add(y);
    }

    @Override
    public void draw(float dx, float dy, int argb, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        this.draw(dx, dy, argb, 1F, matrix, provider, light);
    }

    /** @param brightness of every letter, also of the ones with their own color, as the shadow of the game does */
    public void draw(float dx, float dy, int argb, float brightness, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        if ((argb >>> 24) < 4)
        {
            return;
        }

        for (TextGlyph glyph : this.layout.getGlyphs())
        {
            this.drawGlyph(glyph, dx, dy, colorOf(glyph.letter().style(), argb, brightness), matrix, provider, light);
        }

        for (TextGlyph glyph : this.layout.getGlyphs())
        {
            this.drawBars(glyph, dx, dy, colorOf(glyph.letter().style(), argb, brightness), matrix, provider, light);
        }
    }

    public TextStyle getStyle()
    {
        return this.style;
    }

    /**
     * The background, one box or one for each line.
     *
     * @param trim the space after the last letter of a line, that is not part of it
     */
    public List<float[]> getBackground(float x1, float y1, float x2, float y2, float dx, float dy, float trim, float padding)
    {
        float radius = this.style.get(TextStyleFields.BOX_RADIUS);

        return this.style.get(TextStyleFields.BOX_LINES)
            ? TextBox.ofLines(this.layout, this.x + dx, this.y + dy, trim, padding, radius)
            : TextBox.of(x1 - padding, y1 - padding, x2 + padding, y2 + padding, radius);
    }

    @Override
    public void drawFill(int argb, int gradient, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        this.drawFill(0F, 0F, argb, gradient, matrix, provider, light);
    }

    public void drawFill(float dx, float dy, int argb, int gradient, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        int type = this.style.get(TextStyleFields.GRADIENT);

        if (type == TextGradient.NONE)
        {
            this.draw(dx, dy, argb, matrix, provider, light);

            return;
        }

        TextGradient ramp = new TextGradient(type, this.style.get(TextStyleFields.GRADIENT_ANGLE), this.layout.getWidth(), this.layout.getHeight());

        for (TextGlyph glyph : this.layout.getGlyphs())
        {
            VertexConsumerProvider colored = glyph.letter().style().color() != TextCharStyle.NO_COLOR ? provider
                : (layer) -> new GradientConsumer(provider.getBuffer(layer), ramp, glyph, argb, gradient);

            this.drawGlyph(glyph, dx, dy, colorOf(glyph.letter().style(), argb, 1F), matrix, colored, light);
            this.drawBars(glyph, dx, dy, colorOf(glyph.letter().style(), argb, 1F), matrix, colored, light);
        }
    }

    /** Draws a stroke or a shadow of the letters. */
    public void drawLayer(float dx, float dy, TextLayer layer, int argb, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        if ((argb >>> 24) < 1)
        {
            return;
        }

        for (TextGlyph glyph : this.layout.getGlyphs())
        {
            TextCharStyle style = glyph.letter().style();
            FontStorage storage = BBSModClient.getFonts().getFontStorage(style.font());

            if (storage == null)
            {
                continue;
            }

            Matrix4f placed = this.place(glyph, dx + layer.x(), dy + layer.y(), matrix);

            if (!glyph.letter().isSpace())
            {
                int codePoint = glyph.letter().codePoint();
                GlyphRenderer renderer = layer.grow() <= 0F && layer.blur() <= 0F ? storage.getGlyphRenderer(codePoint) : BBSModClient.getFonts().getEffects().get(storage, codePoint, layer.grow() / glyph.scale(), layer.blur() / glyph.scale());

                drawShape(renderer, storage.getGlyph(codePoint, false), style, argb, placed, provider, light);
            }

            drawBars(storage, glyph, style, layer.grow() / glyph.scale(), argb, placed, provider, light);
        }
    }

    private Matrix4f place(TextGlyph glyph, float dx, float dy, Matrix4f matrix)
    {
        return new Matrix4f(matrix).translate(this.x + glyph.x() + dx, this.y + glyph.y() + dy, 0F).scale(glyph.scale(), glyph.scale(), 1F);
    }

    private void drawGlyph(TextGlyph glyph, float dx, float dy, int color, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        if (glyph.letter().isSpace())
        {
            return;
        }

        TextCharStyle style = glyph.letter().style();
        FontStorage storage = BBSModClient.getFonts().getFontStorage(style.font());

        if (storage == null)
        {
            return;
        }

        Glyph shape = storage.getGlyph(glyph.letter().codePoint(), false);
        GlyphRenderer renderer = style.obfuscated() ? storage.getObfuscatedGlyphRenderer(shape) : storage.getGlyphRenderer(glyph.letter().codePoint());

        drawShape(renderer, shape, style, color, this.place(glyph, dx, dy, matrix), provider, light);
    }

    private static void drawShape(GlyphRenderer renderer, Glyph shape, TextCharStyle style, int color, Matrix4f placed, VertexConsumerProvider provider, int light)
    {
        if (renderer instanceof EmptyGlyphRenderer)
        {
            return;
        }

        VertexConsumer consumer = provider.getBuffer(renderer.getLayer(TextRenderer.TextLayerType.NORMAL));

        for (int i = 0; i < (style.bold() ? 2 : 1); i++)
        {
            renderer.draw(style.italic(), i * shape.getBoldOffset(), 0F, placed, consumer, red(color), green(color), blue(color), alpha(color), light);
        }
    }

    private void drawBars(TextGlyph glyph, float dx, float dy, int color, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        TextCharStyle style = glyph.letter().style();
        FontStorage storage = BBSModClient.getFonts().getFontStorage(style.font());

        if (storage != null)
        {
            drawBars(storage, glyph, style, 0F, color, this.place(glyph, dx, dy, matrix), provider, light);
        }
    }

    private static void drawBars(FontStorage storage, TextGlyph glyph, TextCharStyle style, float grow, int color, Matrix4f placed, VertexConsumerProvider provider, int light)
    {
        if (!style.underline() && !style.strikethrough())
        {
            return;
        }

        GlyphRenderer renderer = storage.getRectangleRenderer();
        VertexConsumer consumer = provider.getBuffer(renderer.getLayer(TextRenderer.TextLayerType.NORMAL));
        float width = glyph.advance() / glyph.scale() + style.tracking();

        if (style.strikethrough())
        {
            bar(renderer, placed, consumer, width, 3.5F, grow, color, light);
        }

        if (style.underline())
        {
            bar(renderer, placed, consumer, width, 8F, grow, color, light);
        }
    }

    private static void bar(GlyphRenderer renderer, Matrix4f matrix, VertexConsumer consumer, float width, float y, float grow, int color, int light)
    {
        renderer.drawRectangle(new GlyphRenderer.Rectangle(-grow, y + 1F + grow, width + grow, y - grow, grow > 0F ? 0F : 0.01F, red(color), green(color), blue(color), alpha(color)), matrix, consumer, light);
    }

    private static int colorOf(TextCharStyle style, int argb, float brightness)
    {
        int rgb = style.color() == TextCharStyle.NO_COLOR ? argb : style.color();

        return argb & 0xFF000000 | (int) ((rgb >> 16 & 0xFF) * brightness) << 16 | (int) ((rgb >> 8 & 0xFF) * brightness) << 8 | (int) ((rgb & 0xFF) * brightness);
    }

    private static float alpha(int color)
    {
        return (color >>> 24) / 255F;
    }

    private static float red(int color)
    {
        return (color >> 16 & 0xFF) / 255F;
    }

    private static float green(int color)
    {
        return (color >> 8 & 0xFF) / 255F;
    }

    private static float blue(int color)
    {
        return (color & 0xFF) / 255F;
    }

    public TextLayout getLayout()
    {
        return this.layout;
    }

    @Override
    public Object key()
    {
        return this.key;
    }
}
