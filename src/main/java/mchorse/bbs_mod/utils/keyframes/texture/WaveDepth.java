package mchorse.bbs_mod.utils.keyframes.texture;

/** What the flat outline of a custom wave does with the depth of a form. */
public enum WaveDepth
{
    /** The outline seen from the front, with the depth counting as it does for a square. */
    PRISM,
    /** The depth is left out: front and back change together. */
    PROJECTION,
    /** The right half of the outline turned around the vertical axis. */
    REVOLVE;

    /** @return the mode stored with that index, or {@link #PRISM} for one out of range */
    public static WaveDepth fromIndex(int index)
    {
        WaveDepth[] depths = values();

        return index >= 0 && index < depths.length ? depths[index] : PRISM;
    }
}
