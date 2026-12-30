package mchorse.bbs_mod.text.style;

/**
 * A letter in its place.
 *
 * @param y the top of the letter: its baseline is {@link TextLayout#ASCENT} times the scale under it
 * @param advance how much of the line it takes, with its scale and without its tracking
 * @param order which letter it is in the reading order
 */
public record TextGlyph(TextChar letter, float x, float y, float scale, float advance, int line, int word, int order)
{}
