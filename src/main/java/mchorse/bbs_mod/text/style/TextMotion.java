package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;

import org.joml.Matrix4f;

import java.util.List;

/** Where the animations of a text have each of its letters at one moment. */
public final class TextMotion
{
    private static final int APPEAR = 1;
    private static final int RISE = 3;
    private static final int DROP = 4;
    private static final int ZOOM = 5;
    private static final int SPIN = 6;

    private static final int UNIT_WORD = 1;
    private static final int UNIT_LINE = 2;

    private static final int KARAOKE_LETTERS = 1;
    private static final int KARAOKE_WORD = 3;

    /** How far a letter comes from, in pixels of the font. */
    private static final float DISTANCE = 8F;
    private static final List<IInterp> EASES = List.of(Interpolations.CUBIC_OUT, Interpolations.LINEAR, Interpolations.BACK_OUT, Interpolations.BOUNCE_OUT);

    private final TextStyle style;
    private final TextTime time;
    private final Box[] units;
    private final Box[] words;
    private final int spokenWord;
    private final float spoken;

    /**
     * How a letter is drawn.
     *
     * @param transform where it is moved from its place in the text, or {@code null}
     * @param color RGB, or {@link TextCharStyle#NO_COLOR} for its own
     */
    public record State(Matrix4f transform, float alpha, int color)
    {}

    /** @return the motion, or {@code null} for a text whose style has none */
    public static TextMotion of(TextLayout layout, TextStyle style, TextTime time)
    {
        return style.get(TextStyleFields.IN) == 0 && style.get(TextStyleFields.OUT) == 0 && style.get(TextStyleFields.KARAOKE) == 0
            ? null : new TextMotion(layout, style, time);
    }

    private TextMotion(TextLayout layout, TextStyle style, TextTime time)
    {
        int unit = style.get(TextStyleFields.MOTION_UNIT);
        List<TextGlyph> glyphs = layout.getGlyphs();
        int count = 0;

        this.style = style;
        this.time = time;

        for (TextGlyph glyph : glyphs)
        {
            count = Math.max(count, indexOf(glyph, unit) + 1);
        }

        this.units = new Box[count];
        this.words = new Box[Math.max(1, layout.getWords())];

        int letters = 0;

        for (TextGlyph glyph : glyphs)
        {
            this.add(this.units, indexOf(glyph, unit), glyph);
            this.add(this.words, glyph.word(), glyph);
            letters = Math.max(letters, glyph.order() + 1);
        }

        this.spoken = time.spoken() * letters;

        int spokenWord = -1;

        for (int i = 0; i < this.words.length; i++)
        {
            if (time.spoken() > 0F && this.words[i] != null && this.words[i].order <= this.spoken)
            {
                spokenWord = i;
            }
        }

        this.spokenWord = spokenWord;
    }

    private static int indexOf(TextGlyph glyph, int unit)
    {
        return unit == UNIT_WORD ? glyph.word() : unit == UNIT_LINE ? glyph.line() : glyph.order();
    }

    /** Spaces do not make a part of the text larger, but they are one when it is of letters. */
    private void add(Box[] boxes, int index, TextGlyph glyph)
    {
        if (boxes[index] == null)
        {
            boxes[index] = new Box(glyph.order());
        }

        Box box = boxes[index];

        if (!glyph.letter().isSpace())
        {
            box.order = Math.min(box.order, glyph.order());
            box.x1 = Math.min(box.x1, glyph.x());
            box.x2 = Math.max(box.x2, glyph.x() + glyph.advance());
            box.y1 = Math.min(box.y1, glyph.y());
            box.y2 = Math.max(box.y2, glyph.y() + TextLayout.ASCENT * glyph.scale());
        }
    }

    public State get(TextGlyph glyph)
    {
        int unit = indexOf(glyph, this.style.get(TextStyleFields.MOTION_UNIT));
        Matrix4f transform = new Matrix4f();
        float alpha = this.apply(transform, this.units[unit], this.style.get(TextStyleFields.IN), this.progress(unit, this.time.in()))
            * this.apply(transform, this.units[unit], this.style.get(TextStyleFields.OUT), 1F - this.progress(unit, this.time.out()));
        int color = TextCharStyle.NO_COLOR;

        if (this.isSpoken(glyph))
        {
            color = this.style.get(TextStyleFields.KARAOKE_COLOR).getRGBColor() & 0xFFFFFF;
        }

        if (this.style.get(TextStyleFields.KARAOKE) != 0 && glyph.word() == this.spokenWord && this.time.spoken() < 1F)
        {
            scale(transform, this.words[glyph.word()], this.style.get(TextStyleFields.KARAOKE_SIZE), 0F);
        }

        return new State(transform, alpha, color);
    }

    private boolean isSpoken(TextGlyph glyph)
    {
        int mode = this.style.get(TextStyleFields.KARAOKE);

        if (mode == 0 || this.time.spoken() <= 0F)
        {
            return false;
        }

        return mode == KARAOKE_LETTERS ? glyph.order() < this.spoken : mode == KARAOKE_WORD ? glyph.word() == this.spokenWord : glyph.word() <= this.spokenWord;
    }

    /** The parts of the text go one after the other, each one starting before the last one ends if they overlap. */
    private float progress(int unit, float progress)
    {
        float step = 1F - this.style.get(TextStyleFields.MOTION_OVERLAP);
        float length = 1F / (1F + (this.units.length - 1) * step);

        /* The last one must end at 1 */
        return progress >= 1F ? 1F : TextTime.clamp((progress - unit * step * length) / length);
    }

    /**
     * @param progress 0 when the letter is not there, 1 when it is in its place
     * @return its opacity
     */
    private float apply(Matrix4f transform, Box box, int effect, float progress)
    {
        if (effect == 0 || progress >= 1F)
        {
            return 1F;
        }

        if (effect == APPEAR || progress <= 0F)
        {
            return progress > 0F ? 1F : 0F;
        }

        float eased = EASES.get(this.style.get(TextStyleFields.MOTION_EASE)).interpolate(0F, 1F, progress);

        switch (effect)
        {
            case RISE -> transform.translate(0F, DISTANCE * (1F - eased), 0F);
            case DROP -> transform.translate(0F, -DISTANCE * (1F - eased), 0F);
            case ZOOM -> scale(transform, box, eased, 0F);
            case SPIN -> scale(transform, box, eased, (float) Math.PI / 2F * (eased - 1F));
            default -> {}
        }

        return progress;
    }

    private static void scale(Matrix4f transform, Box box, float scale, float angle)
    {
        if (box.x2 < box.x1)
        {
            return;
        }

        float x = (box.x1 + box.x2) / 2F;
        float y = (box.y1 + box.y2) / 2F;

        /* A letter of no size cannot be drawn */
        transform.translate(x, y, 0F).rotateZ(angle).scale(Math.max(1.0E-3F, scale), Math.max(1.0E-3F, scale), 1F).translate(-x, -y, 0F);
    }

    /** How far out of the text its letters can get at any moment. */
    public float reach()
    {
        int in = this.style.get(TextStyleFields.IN);
        int out = this.style.get(TextStyleFields.OUT);
        float size = this.style.get(TextStyleFields.KARAOKE) == 0 ? 0F : Math.max(0F, this.style.get(TextStyleFields.KARAOKE_SIZE) - 1F);
        float reach = in > APPEAR || out > APPEAR ? DISTANCE * 1.5F : 0F;

        /* The overshoot of an ease is a tenth */
        return Math.max(reach, Math.max(widest(this.units) * (in >= ZOOM || out >= ZOOM ? in == SPIN || out == SPIN ? 0.6F : 0.1F : 0F), widest(this.words) * size / 2F));
    }

    private static float widest(Box[] boxes)
    {
        float width = 0F;

        for (Box box : boxes)
        {
            width = box == null ? width : Math.max(width, Math.max(box.x2 - box.x1, box.y2 - box.y1));
        }

        return width;
    }

    /** What is equal for two motions that draw the same. */
    public Object key()
    {
        return List.of(this.time, this.style.toData());
    }

    private static final class Box
    {
        private int order;
        private float x1 = Float.POSITIVE_INFINITY;
        private float y1 = Float.POSITIVE_INFINITY;
        private float x2 = Float.NEGATIVE_INFINITY;
        private float y2 = Float.NEGATIVE_INFINITY;

        private Box(int order)
        {
            this.order = order;
        }
    }
}
