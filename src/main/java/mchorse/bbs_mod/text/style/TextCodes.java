package mchorse.bbs_mod.text.style;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the formatting codes of the game out of a written text. A bracket starts a code as the section sign does, and <code>\[</code> is a bracket
 * (see <code>StringUtils#processColoredText</code>).
 */
public final class TextCodes
{
    private static final int[] COLORS = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private TextCodes()
    {}

    public static List<TextChar> parse(String text, TextCharStyle base)
    {
        List<TextChar> out = new ArrayList<>(text.length());
        TextCharStyle style = base;

        for (int i = 0; i < text.length();)
        {
            int cp = text.codePointAt(i);

            if (cp == '\\' && i + 1 < text.length() && text.charAt(i + 1) == '[')
            {
                out.add(new TextChar('[', i, style));
                i += 2;

                continue;
            }

            if (cp == '[' || cp == '\u00A7')
            {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n')
                {
                    i += 1;

                    continue;
                }

                if (i + 1 < text.length())
                {
                    style = apply(style, base, Character.toLowerCase(text.charAt(i + 1)));
                }

                i += 2;

                continue;
            }

            if (cp == '\r')
            {
                boolean pair = i + 1 < text.length() && text.charAt(i + 1) == '\n';

                if (!pair)
                {
                    out.add(new TextChar('\n', i, style));
                }

                i += 1;

                continue;
            }

            out.add(new TextChar(cp, i, style));
            i += Character.charCount(cp);
        }

        return out;
    }

    private static TextCharStyle apply(TextCharStyle style, TextCharStyle base, char code)
    {
        int color = Character.digit(code, 16);

        if (color >= 0)
        {
            /* A color ends the looks before it, as in the game */
            return base.withColor(COLORS[color]);
        }

        return switch (code)
        {
            case 'k' -> style.withLook(style.bold(), style.italic(), style.underline(), style.strikethrough(), true);
            case 'l' -> style.withLook(true, style.italic(), style.underline(), style.strikethrough(), style.obfuscated());
            case 'm' -> style.withLook(style.bold(), style.italic(), style.underline(), true, style.obfuscated());
            case 'n' -> style.withLook(style.bold(), style.italic(), true, style.strikethrough(), style.obfuscated());
            case 'o' -> style.withLook(style.bold(), true, style.underline(), style.strikethrough(), style.obfuscated());
            case 'r' -> base;
            default -> style;
        };
    }
}
