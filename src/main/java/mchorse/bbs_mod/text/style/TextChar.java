package mchorse.bbs_mod.text.style;

/** @param index where the letter is in the written text, with its formatting codes */
public record TextChar(int codePoint, int index, TextCharStyle style)
{
    public TextChar withCodePoint(int codePoint)
    {
        return new TextChar(codePoint, this.index, this.style);
    }

    public TextChar withStyle(TextCharStyle style)
    {
        return new TextChar(this.codePoint, this.index, style);
    }

    public boolean isSpace()
    {
        return this.codePoint == ' ' || this.codePoint == '\t';
    }
}
