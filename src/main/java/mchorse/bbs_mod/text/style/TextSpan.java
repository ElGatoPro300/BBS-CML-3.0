package mchorse.bbs_mod.text.style;

import java.util.Objects;

/**
 * A look for some letters of a text.
 *
 * @param from the first letter in the written text, with its formatting codes, and {@code to} the one after the last
 * @param font its font, or {@code null} for the one of the text
 * @param style only the properties that were given a value count
 */
public record TextSpan(int from, int to, String font, TextStyle style)
{
    public TextSpan withRange(int from, int to)
    {
        return new TextSpan(from, to, this.font, this.style);
    }

    public boolean isEmpty()
    {
        return this.to <= this.from || this.font == null && this.style.getFields().isEmpty();
    }

    boolean looksAs(TextSpan span)
    {
        return Objects.equals(this.font, span.font) && this.style.toData().equals(span.style.toData());
    }
}
