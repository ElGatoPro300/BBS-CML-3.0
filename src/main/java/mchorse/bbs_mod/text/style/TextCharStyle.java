package mchorse.bbs_mod.text.style;

/**
 * How one letter looks.
 *
 * @param font the font, or an empty text for the one of the game
 * @param color RGB, or {@link #NO_COLOR} for the color of the whole text
 * @param size a multiple of the size of the font
 * @param tracking extra space after the letter, in pixels of the font
 * @param baseline how much the letter is raised, in pixels of the font
 */
public record TextCharStyle(String font, int color, boolean bold, boolean italic, boolean underline, boolean strikethrough, boolean obfuscated, float size, float tracking, float baseline)
{
    public static final int NO_COLOR = -1;
    public static final TextCharStyle PLAIN = new TextCharStyle("", NO_COLOR, false, false, false, false, false, 1F, 0F, 0F);

    public TextCharStyle withFont(String font)
    {
        return new TextCharStyle(font, this.color, this.bold, this.italic, this.underline, this.strikethrough, this.obfuscated, this.size, this.tracking, this.baseline);
    }

    public TextCharStyle withColor(int color)
    {
        return new TextCharStyle(this.font, color, this.bold, this.italic, this.underline, this.strikethrough, this.obfuscated, this.size, this.tracking, this.baseline);
    }

    public TextCharStyle withLook(boolean bold, boolean italic, boolean underline, boolean strikethrough, boolean obfuscated)
    {
        return new TextCharStyle(this.font, this.color, bold, italic, underline, strikethrough, obfuscated, this.size, this.tracking, this.baseline);
    }

    public TextCharStyle withMetrics(float size, float tracking, float baseline)
    {
        return new TextCharStyle(this.font, this.color, this.bold, this.italic, this.underline, this.strikethrough, this.obfuscated, size, tracking, baseline);
    }
}
