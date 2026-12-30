package mchorse.bbs_mod.text.style;

/** What the layout has to know of the fonts, in pixels of the font at its own size. */
public interface ITextMetrics
{
    float advance(String font, int codePoint, boolean bold);

    /** How much closer (negative) or further the second letter goes after the first one. */
    float kerning(String font, int left, int right);
}
