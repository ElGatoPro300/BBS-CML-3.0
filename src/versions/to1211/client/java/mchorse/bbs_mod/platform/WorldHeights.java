package mchorse.bbs_mod.platform;

import net.minecraft.world.level.LevelHeightAccessor;

/** How high a world goes. */
public final class WorldHeights
{
    private WorldHeights()
    {}

    /** The lowest block. */
    public static int bottom(LevelHeightAccessor world)
    {
        return world.getMinBuildHeight();
    }

    /** The first block over the highest one. */
    public static int top(LevelHeightAccessor world)
    {
        return world.getMaxBuildHeight();
    }

    public static int bottomSection(LevelHeightAccessor world)
    {
        return world.getMinSection();
    }

    /** The highest section, which is a part of the world. */
    public static int topSection(LevelHeightAccessor world)
    {
        return world.getMaxSection() - 1;
    }
}
