package mchorse.bbs_mod.utils.background;

/**
 * Scaling modes for custom background images.
 */
public enum BackgroundImageFit
{
    COVER(0),
    CONTAIN(1),
    STRETCH(2),
    TILE(3);

    private final int index;

    BackgroundImageFit(int index)
    {
        this.index = index;
    }

    public int getIndex()
    {
        return this.index;
    }

    public static BackgroundImageFit fromIndex(int index)
    {
        BackgroundImageFit[] values = values();

        if (index >= 0 && index < values.length)
        {
            return values[index];
        }

        return COVER;
    }
}
