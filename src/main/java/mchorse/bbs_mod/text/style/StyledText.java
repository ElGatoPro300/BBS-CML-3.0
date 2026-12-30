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
            out.add(withScript(withCase(letter, style.get(TextStyleFields.CASE)), style.get(TextStyleFields.SCRIPT)));
        }

        return out;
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
