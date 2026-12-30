package mchorse.bbs_mod.text.style;

import java.util.ArrayList;
import java.util.List;

/** Puts a style on the letters of a written text. */
public final class StyledText
{
    private static final int CASE_UPPER = 1;
    private static final int CASE_LOWER = 2;
    private static final int CASE_SMALL_CAPS = 3;
    private static final int SCRIPT_SUPER = 1;
    private static final float SMALL_CAPS_SIZE = 0.75F;
    private static final float SCRIPT_SIZE = 0.6F;
    /** How much a superscript is raised and a subscript lowered, in pixels of the font at the size of the text. */
    private static final float SUPER_RISE = 3.5F;
    private static final float SUB_RISE = -1.5F;

    private StyledText()
    {}

    public static List<TextChar> letters(String text, String font, TextStyle style)
    {
        TextCharStyle base = TextCharStyle.PLAIN
            .withFont(font)
            .withLook(style.get(TextStyleFields.BOLD), style.get(TextStyleFields.ITALIC), style.get(TextStyleFields.UNDERLINE), style.get(TextStyleFields.STRIKETHROUGH), false)
            .withMetrics(style.get(TextStyleFields.SIZE), style.get(TextStyleFields.TRACKING), style.get(TextStyleFields.BASELINE));
        List<TextChar> letters = TextCodes.parse(text, base);
        List<TextChar> out = new ArrayList<>(letters.size());

        for (TextChar letter : letters)
        {
            TextSpan span = style.getSpans().at(letter.index());
            TextStyle own = span == null ? style : span.style();
            TextChar styled = span == null ? letter : letter.withStyle(withSpan(letter.style(), span));

            out.add(withScript(withCase(styled, own.has(TextStyleFields.CASE) ? own.get(TextStyleFields.CASE) : style.get(TextStyleFields.CASE)),
                own.has(TextStyleFields.SCRIPT) ? own.get(TextStyleFields.SCRIPT) : style.get(TextStyleFields.SCRIPT)));
        }

        return out;
    }

    /** What the letters were given is over the style of the text and over its formatting codes. */
    private static TextCharStyle withSpan(TextCharStyle letter, TextSpan span)
    {
        TextStyle style = span.style();
        TextCharStyle out = span.font() == null ? letter : letter.withFont(span.font());

        if (style.has(TextStyleFields.LETTER_COLOR))
        {
            out = out.withColor(style.get(TextStyleFields.LETTER_COLOR).getRGBColor() & 0xFFFFFF);
        }

        return out.withLook(
            style.has(TextStyleFields.BOLD) ? style.get(TextStyleFields.BOLD) : out.bold(),
            style.has(TextStyleFields.ITALIC) ? style.get(TextStyleFields.ITALIC) : out.italic(),
            style.has(TextStyleFields.UNDERLINE) ? style.get(TextStyleFields.UNDERLINE) : out.underline(),
            style.has(TextStyleFields.STRIKETHROUGH) ? style.get(TextStyleFields.STRIKETHROUGH) : out.strikethrough(),
            out.obfuscated()
        ).withMetrics(
            out.size() * style.get(TextStyleFields.LETTER_SIZE),
            style.has(TextStyleFields.TRACKING) ? style.get(TextStyleFields.TRACKING) : out.tracking(),
            style.has(TextStyleFields.BASELINE) ? style.get(TextStyleFields.BASELINE) : out.baseline()
        );
    }

    public static TextLayout layout(List<TextChar> letters, TextStyle style, float maxWidth, float leading, float align, ITextMetrics metrics)
    {
        return TextLayout.of(letters, new TextLayout.Options(maxWidth, leading, style.get(TextStyleFields.SIZE), align, style.get(TextStyleFields.JUSTIFY), style.get(TextStyleFields.KERNING)), metrics);
    }

    private static TextChar withCase(TextChar letter, int mode)
    {
        int cp = letter.codePoint();

        return switch (mode)
        {
            case CASE_UPPER -> letter.withCodePoint(Character.toUpperCase(cp));
            case CASE_LOWER -> letter.withCodePoint(Character.toLowerCase(cp));
            case CASE_SMALL_CAPS -> Character.toUpperCase(cp) == cp ? letter
                : letter.withCodePoint(Character.toUpperCase(cp)).withStyle(scaled(letter.style(), SMALL_CAPS_SIZE, 0F));
            default -> letter;
        };
    }

    private static TextChar withScript(TextChar letter, int mode)
    {
        return mode == 0 ? letter : letter.withStyle(scaled(letter.style(), SCRIPT_SIZE, mode == SCRIPT_SUPER ? SUPER_RISE : SUB_RISE));
    }

    /** The baseline is in pixels of the letter, that are smaller with it. */
    private static TextCharStyle scaled(TextCharStyle style, float size, float rise)
    {
        return style.withMetrics(style.size() * size, style.tracking(), (style.baseline() + rise) / size);
    }
}
