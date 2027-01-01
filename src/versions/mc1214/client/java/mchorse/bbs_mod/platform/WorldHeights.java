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
        return world.getMinY();
    }

    /** The first block over the highest one. */
    public static int top(LevelHeightAccessor world)
    {
        return world.getMaxY() + 1;
    }

    public static int bottomSection(LevelHeightAccessor world)
    {
        return world.getMinSectionY();
    }

    /** The highest section, which is a part of the world. */
    public static int topSection(LevelHeightAccessor world)
    {
        return world.getMaxSectionY();
    }
}
