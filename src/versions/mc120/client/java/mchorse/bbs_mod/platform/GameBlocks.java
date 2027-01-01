package mchorse.bbs_mod.platform;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnchantmentTableBlockEntity;

/** What the blocks of the game show. */
public final class GameBlocks
{
    private GameBlocks()
    {}

    /** Opens the book of an enchanting table; any other block stays as it is. */
    public static void openBook(BlockEntity entity, float progress)
    {
        if (entity instanceof EnchantmentTableBlockEntity table)
        {
            table.oOpen = progress;
            table.open = progress;
        }
    }
}
