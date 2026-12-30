package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.text.style.TextBox;
import mchorse.bbs_mod.text.style.TextCharStyle;
import mchorse.bbs_mod.text.style.TextGlyph;
import mchorse.bbs_mod.text.style.TextGradient;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.text.style.TextLayout;
import mchorse.bbs_mod.text.style.TextMotion;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleFields;

import net.minecraft.client.font.BakedGlyph;
import net.minecraft.client.font.EffectGlyph;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.TextDrawable;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.text.Style;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Letters placed one by one by {@link TextLayout}. Each one is still a quad of the atlas of its font, so the layers and the packs treat it as text. */
public final class StyledTextArt implements ITextArt
{
    private static final Random OBFUSCATION = Random.create();
    private static final TextMotion.State STILL = new TextMotion.State(null, 1F, TextCharStyle.NO_COLOR);

    private final TextLayout layout;
    private final TextStyle style;
    private final TextMotion motion;
    private final float x;
    private final float y;
    private final List<Object> key;

    /**
     * @param motion where the letters are at this moment, or {@code null}
     * @param x where the left side of the text is, and {@code y} its top, in pixels of the font
     */
    public StyledTextArt(TextLayout layout, TextStyle style, TextMotion motion, float x, float y)
    {
        this.layout = layout;
        this.style = style;
        this.motion = motion;
        this.x = x;
        this.y = y;
        this.key = new ArrayList<>(layout.getGlyphs());
        this.key.add(x);
        this.key.add(y);

        if (motion != null)
        {
            this.key.add(motion.key());
        }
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
            TextMotion.State state = this.stateOf(glyph);

            this.drawGlyph(glyph, state, dx, dy, colorOf(glyph.letter().style(), state, argb, brightness), matrix, provider, light);
        }

        for (TextGlyph glyph : this.layout.getGlyphs())
        {
            TextMotion.State state = this.stateOf(glyph);

            this.drawBars(glyph, state, dx, dy, colorOf(glyph.letter().style(), state, argb, brightness), matrix, provider, light);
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
            TextMotion.State state = this.stateOf(glyph);
            boolean own = glyph.letter().style().color() != TextCharStyle.NO_COLOR || state.color() != TextCharStyle.NO_COLOR;
            VertexConsumerProvider colored = own ? provider
                : (layer) -> new GradientConsumer(provider.getBuffer(layer), ramp, glyph, faded(argb, state), faded(gradient, state));
            int color = colorOf(glyph.letter().style(), state, argb, 1F);

            this.drawGlyph(glyph, state, dx, dy, color, matrix, colored, light);
            this.drawBars(glyph, state, dx, dy, color, matrix, colored, light);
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

            TextMotion.State state = this.stateOf(glyph);
            int color = faded(argb, state);

            if (storage == null || (color >>> 24) == 0)
            {
                continue;
            }

            Matrix4f placed = this.place(glyph, state, dx + layer.x(), dy + layer.y(), matrix);

            if (!glyph.letter().isSpace())
            {
                int codePoint = glyph.letter().codePoint();
                BakedGlyph shape = storage.getGlyphs(false).get(codePoint);
                BakedGlyph renderer = layer.grow() <= 0F && layer.blur() <= 0F ? shape : BBSModClient.getFonts().getEffects().get(storage, codePoint, layer.grow() / glyph.scale(), layer.blur() / glyph.scale());

                drawShape(renderer, shape, style, color, placed, provider, light);
            }

            drawBars(storage, glyph, style, layer.grow() / glyph.scale(), color, placed, provider, light);
        }
    }

    private TextMotion.State stateOf(TextGlyph glyph)
    {
        return this.motion == null ? STILL : this.motion.get(glyph);
    }

    private static int faded(int argb, TextMotion.State state)
    {
        return Math.round((argb >>> 24) * state.alpha()) << 24 | argb & 0xFFFFFF;
    }

    private Matrix4f place(TextGlyph glyph, TextMotion.State state, float dx, float dy, Matrix4f matrix)
    {
        Matrix4f placed = new Matrix4f(matrix).translate(this.x + dx, this.y + dy, 0F);

        if (state.transform() != null)
        {
            placed.mul(state.transform());
        }

        return placed.translate(glyph.x(), glyph.y(), 0F).scale(glyph.scale(), glyph.scale(), 1F);
    }

    private void drawGlyph(TextGlyph glyph, TextMotion.State state, float dx, float dy, int color, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        if (glyph.letter().isSpace() || (color >>> 24) == 0)
        {
            return;
        }

        TextCharStyle style = glyph.letter().style();
        FontStorage storage = BBSModClient.getFonts().getFontStorage(style.font());

        if (storage == null)
        {
            return;
        }

        BakedGlyph shape = storage.getGlyphs(false).get(glyph.letter().codePoint());
        BakedGlyph renderer = style.obfuscated() ? storage.getGlyphs(false).getObfuscated(OBFUSCATION, MathHelper.ceil(shape.getMetrics().getAdvance(false))) : shape;

        drawShape(renderer, shape, style, color, this.place(glyph, state, dx, dy, matrix), provider, light);
    }

    private static void drawShape(BakedGlyph renderer, BakedGlyph shape, TextCharStyle style, int color, Matrix4f placed, VertexConsumerProvider provider, int light)
    {
        if (renderer == null)
        {
            return;
        }

        TextDrawable drawable = renderer.create(0F, 0F, color, 0, Style.EMPTY.withItalic(style.italic()).withBold(style.bold()), shape.getMetrics().getBoldOffset(), 0F);

        /* A letter without a picture has nothing to draw */
        if (drawable != null)
        {
            drawable.render(placed, provider.getBuffer(drawable.getRenderLayer(TextRenderer.TextLayerType.NORMAL)), light, false);
        }
    }

    private void drawBars(TextGlyph glyph, TextMotion.State state, float dx, float dy, int color, Matrix4f matrix, VertexConsumerProvider provider, int light)
    {
        TextCharStyle style = glyph.letter().style();
        FontStorage storage = BBSModClient.getFonts().getFontStorage(style.font());

        if (storage != null && (color >>> 24) != 0)
        {
            drawBars(storage, glyph, style, 0F, color, this.place(glyph, state, dx, dy, matrix), provider, light);
        }
    }

    private static void drawBars(FontStorage storage, TextGlyph glyph, TextCharStyle style, float grow, int color, Matrix4f placed, VertexConsumerProvider provider, int light)
    {
        if (!style.underline() && !style.strikethrough())
        {
            return;
        }

        EffectGlyph renderer = storage.getRectangleBakedGlyph();
        float width = glyph.advance() / glyph.scale() + style.tracking();

        if (style.strikethrough())
        {
            bar(renderer, placed, provider, width, 3.5F, grow, color, light);
        }

        if (style.underline())
        {
            bar(renderer, placed, provider, width, 8F, grow, color, light);
        }
    }

    private static void bar(EffectGlyph renderer, Matrix4f matrix, VertexConsumerProvider provider, float width, float y, float grow, int color, int light)
    {
        TextDrawable drawable = renderer.create(-grow, y - grow, width + grow, y + 1F + grow, grow > 0F ? 0F : 0.01F, color, 0, 0F);

        drawable.render(matrix, provider.getBuffer(drawable.getRenderLayer(TextRenderer.TextLayerType.NORMAL)), light, false);
    }

    private static int colorOf(TextCharStyle style, TextMotion.State state, int argb, float brightness)
    {
        int own = state.color() == TextCharStyle.NO_COLOR ? style.color() : state.color();
        int rgb = own == TextCharStyle.NO_COLOR ? argb : own;

        return faded(argb, state) & 0xFF000000 | (int) ((rgb >> 16 & 0xFF) * brightness) << 16 | (int) ((rgb >> 8 & 0xFF) * brightness) << 8 | (int) ((rgb & 0xFF) * brightness);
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
