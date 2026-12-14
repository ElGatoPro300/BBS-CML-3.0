package mchorse.bbs_mod.lighting;

/**
 * Update quality / cadence modes for the native BBS dynamic lighting engine.
 */
public enum DynamicLightMode
{
    OFF(0, -1L),
    FAST(1, 100L),
    FANCY(2, 50L),
    REALTIME(3, 0L);

    public static final DynamicLightMode[] VALUES = values();

    private final int index;
    private final long updateIntervalMs;

    public static DynamicLightMode fromIndex(int index)
    {
        for (DynamicLightMode mode : VALUES)
        {
            if (mode.index == index)
            {
                return mode;
            }
        }

        return FANCY;
    }

    DynamicLightMode(int index, long updateIntervalMs)
    {
        this.index = index;
        this.updateIntervalMs = updateIntervalMs;
    }

    public int getIndex()
    {
        return this.index;
    }

    public long getUpdateIntervalMs()
    {
        return this.updateIntervalMs;
    }

    public boolean isEnabled()
    {
        return this != OFF;
    }
}
