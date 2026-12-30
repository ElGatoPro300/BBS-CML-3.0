package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.text.ArabicShaper;

import java.text.Bidi;
import java.util.ArrayList;
import java.util.List;

/** Places the letters of a text: the lines, their wrapping and alignment, the scripts written from right to left. In pixels of the font. */
public final class TextLayout
{
    /** From the top of a letter to its baseline, and the height of a line of text. */
    public static final float ASCENT = 7F;

    private final List<TextGlyph> glyphs = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private float width;
    private float height;
    private int words;

    /** @param first the first glyph of the line, and {@code last} the one after its last one */
    public record Line(int first, int last, float x, float y, float width, float height)
    {}

    /**
     * @param maxWidth where the lines are wrapped, or 0 to only break them where the text does
     * @param leading from a baseline to the next one, for letters of size 1
     * @param size the size of a line without letters
     * @param align 0 to the left, 1 to the right
     */
    public record Options(float maxWidth, float leading, float size, float align, boolean justify, boolean kerning)
    {}

    public static TextLayout of(List<TextChar> text, Options options, ITextMetrics metrics)
    {
        TextLayout layout = new TextLayout();
        List<Row> rows = new ArrayList<>();
        int start = 0;

        for (int i = 0; i <= text.size(); i++)
        {
            if (i == text.size() || text.get(i).codePoint() == '\n')
            {
                wrap(shape(text.subList(start, i)), options, metrics, rows);
                start = i + 1;
            }
        }

        layout.place(rows, options, metrics);

        return layout;
    }

    /** Letters of the Arabic script take the form that joins them to the ones beside them; two of them can become one. */
    private static List<TextChar> shape(List<TextChar> text)
    {
        StringBuilder source = new StringBuilder();

        for (TextChar letter : text)
        {
            source.appendCodePoint(letter.codePoint());
        }

        if (!ArabicShaper.containsArabicScript(source.toString()))
        {
            return new ArrayList<>(text);
        }

        int[] shaped = ArabicShaper.shape(source.toString()).codePoints().toArray();
        List<TextChar> out = new ArrayList<>(shaped.length);
        int i = 0;

        for (int cp : shaped)
        {
            if (i >= text.size())
            {
                break;
            }

            boolean ligature = cp >= 0xFEF5 && cp <= 0xFEFC && text.get(i).codePoint() == 0x0644;

            out.add(text.get(i).withCodePoint(cp));
            i += ligature ? 2 : 1;
        }

        return out;
    }

    private static void wrap(List<TextChar> text, Options options, ITextMetrics metrics, List<Row> rows)
    {
        int start = 0;

        while (options.maxWidth() > 0F)
        {
            float width = 0F;
            int space = -1;
            int end = start;

            while (end < text.size())
            {
                TextChar letter = text.get(end);

                if (letter.isSpace())
                {
                    space = end;
                }
                else if (width + advance(letter, metrics) + kerning(text, start, end, options, metrics) > options.maxWidth() && end > start)
                {
                    break;
                }

                width += kerning(text, start, end, options, metrics) + advance(letter, metrics) + tracking(letter);
                end += 1;
            }

            if (end >= text.size())
            {
                break;
            }

            int cut = space > start ? space : end;

            rows.add(new Row(trim(text.subList(start, cut)), false));
            start = cut;

            while (space >= start && start < text.size() && text.get(start).isSpace())
            {
                start += 1;
            }
        }

        rows.add(new Row(new ArrayList<>(text.subList(start, text.size())), true));
    }

    private static List<TextChar> trim(List<TextChar> text)
    {
        int end = text.size();

        while (end > 0 && text.get(end - 1).isSpace())
        {
            end -= 1;
        }

        return new ArrayList<>(text.subList(0, end));
    }

    private static float advance(TextChar letter, ITextMetrics metrics)
    {
        return metrics.advance(letter.style().font(), letter.codePoint(), letter.style().bold()) * letter.style().size();
    }

    private static float tracking(TextChar letter)
    {
        return letter.style().tracking() * letter.style().size();
    }

    private static float kerning(List<TextChar> text, int start, int index, Options options, ITextMetrics metrics)
    {
        if (!options.kerning() || index <= start)
        {
            return 0F;
        }

        TextChar left = text.get(index - 1);
        TextChar right = text.get(index);

        return !left.style().font().equals(right.style().font()) ? 0F
            : metrics.kerning(left.style().font(), left.codePoint(), right.codePoint()) * Math.min(left.style().size(), right.style().size());
    }

    /** The letters of a line in the order they are drawn from left to right. */
    private static List<Placed> reorder(List<TextChar> text)
    {
        char[] chars = new char[text.size()];
        List<Placed> out = new ArrayList<>(text.size());

        for (int i = 0; i < chars.length; i++)
        {
            int cp = text.get(i).codePoint();

            chars[i] = Character.isBmpCodePoint(cp) ? (char) cp : '\uFFFC';
            out.add(new Placed(text.get(i), i));
        }

        if (!Bidi.requiresBidi(chars, 0, chars.length))
        {
            return out;
        }

        Bidi bidi = new Bidi(new String(chars), Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
        byte[] levels = new byte[chars.length];

        for (int i = 0; i < chars.length; i++)
        {
            levels[i] = (byte) bidi.getLevelAt(i);

            if ((levels[i] & 1) == 1)
            {
                out.set(i, new Placed(text.get(i).withCodePoint(mirror(text.get(i).codePoint())), i));
            }
        }

        Placed[] visual = out.toArray(new Placed[0]);

        Bidi.reorderVisually(levels, 0, visual, 0, visual.length);

        return List.of(visual);
    }

    private static int mirror(int cp)
    {
        String pairs = "()[]{}<>\u00AB\u00BB";
        int index = pairs.indexOf(cp);

        return index < 0 ? cp : pairs.charAt(index ^ 1);
    }

    private void place(List<Row> rows, Options options, ITextMetrics metrics)
    {
        List<List<Placed>> ordered = new ArrayList<>(rows.size());
        float[] widths = new float[rows.size()];

        for (int i = 0; i < widths.length; i++)
        {
            List<Placed> line = reorder(rows.get(i).text());

            ordered.add(line);
            widths[i] = lineWidth(line, options, metrics);
            this.width = Math.max(this.width, widths[i]);
        }

        if (options.justify() && options.maxWidth() > 0F && rows.stream().anyMatch((row) -> !row.last()))
        {
            this.width = Math.max(this.width, options.maxWidth());
        }

        float baseline = 0F;
        int order = 0;

        for (int i = 0; i < widths.length; i++)
        {
            Row row = rows.get(i);
            float size = row.size(options.size());

            baseline += i == 0 ? ASCENT * size : options.leading() * size;

            long spaces = row.text().stream().filter(TextChar::isSpace).count();
            boolean justified = options.justify() && !row.last() && spaces > 0;
            float gap = justified ? (this.width - widths[i]) / spaces : 0F;
            float x = justified ? 0F : (this.width - widths[i]) * options.align();

            this.placeLine(ordered.get(i), row.text(), new float[] {x, baseline, size, gap}, order, options, metrics);
            order += row.text().size();
        }

        this.height = baseline;
    }

    /** @param place where the line starts, its baseline, the size of its largest letter and what each space of it is widened */
    private void placeLine(List<Placed> line, List<TextChar> logical, float[] place, int order, Options options, ITextMetrics metrics)
    {
        int first = this.glyphs.size();
        int[] words = this.countWords(logical);
        List<TextChar> visual = letters(line);
        float x = place[0];

        for (int i = 0; i < line.size(); i++)
        {
            TextChar letter = line.get(i).letter();
            TextCharStyle style = letter.style();
            float advance = advance(letter, metrics) + (letter.isSpace() ? place[3] : 0F);

            x += kerning(visual, 0, i, options, metrics);
            this.glyphs.add(new TextGlyph(letter, x, place[1] - (ASCENT + style.baseline()) * style.size(), style.size(), advance, this.lines.size(), words[line.get(i).index()], order + line.get(i).index()));
            x += advance + tracking(letter);
        }

        float end = line.isEmpty() ? x : x - tracking(visual.get(visual.size() - 1));

        this.lines.add(new Line(first, this.glyphs.size(), place[0], place[1] - ASCENT * place[2], end - place[0], ASCENT * place[2]));
    }

    private int[] countWords(List<TextChar> text)
    {
        int[] out = new int[text.size()];
        boolean inside = false;

        for (int i = 0; i < out.length; i++)
        {
            boolean space = text.get(i).isSpace();

            if (!space && !inside)
            {
                this.words += 1;
            }

            inside = !space;
            out[i] = Math.max(0, this.words - 1);
        }

        return out;
    }

    private static List<TextChar> letters(List<Placed> line)
    {
        List<TextChar> out = new ArrayList<>(line.size());

        for (Placed placed : line)
        {
            out.add(placed.letter());
        }

        return out;
    }

    private static float lineWidth(List<Placed> line, Options options, ITextMetrics metrics)
    {
        List<TextChar> text = letters(line);
        float width = 0F;

        for (int i = 0; i < text.size(); i++)
        {
            width += kerning(text, 0, i, options, metrics) + advance(text.get(i), metrics) + (i + 1 < text.size() ? tracking(text.get(i)) : 0F);
        }

        return width;
    }

    private TextLayout()
    {}

    public List<TextGlyph> getGlyphs()
    {
        return this.glyphs;
    }

    public List<Line> getLines()
    {
        return this.lines;
    }

    public float getWidth()
    {
        return this.width;
    }

    public float getHeight()
    {
        return this.height;
    }

    public int getWords()
    {
        return this.words;
    }

    /** A line in the order it is read. The last one of its paragraph is never justified. */
    private record Row(List<TextChar> text, boolean last)
    {
        float size(float empty)
        {
            float size = 0F;

            for (TextChar letter : this.text)
            {
                size = Math.max(size, letter.style().size());
            }

            return size <= 0F ? empty : size;
        }
    }

    private record Placed(TextChar letter, int index)
    {}
}
