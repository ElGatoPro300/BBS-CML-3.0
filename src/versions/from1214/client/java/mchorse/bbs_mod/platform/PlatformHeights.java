package mchorse.bbs_mod.platform;

import net.minecraft.world.level.LevelHeightAccessor;

/** A world of BBS that begins at some height. */
public interface PlatformHeights extends LevelHeightAccessor
{
    /** The lowest block. */
    int bottom();

    @Override
    default int getMinY()
    {
        return this.bottom();
    }
}
