package mchorse.bbs_mod.utils.background;

/**
 * Available backdrop styles rendered by the unified UI background engine.
 */
public enum BackgroundStyle
{
    AURORA(0),
    OCEAN(1),
    GRADIENT(2),
    IMAGE(3),
    SOLID(4),
    WORLD(5);

    private final int index;

    BackgroundStyle(int index)
    {
        this.index = index;
    }

    public int getIndex()
    {
        return this.index;
    }

    public static BackgroundStyle fromIndex(int index)
    {
        BackgroundStyle[] values = values();

        if (index >= 0 && index < values.length)
        {
            return values[index];
        }

        return AURORA;
    }
}
