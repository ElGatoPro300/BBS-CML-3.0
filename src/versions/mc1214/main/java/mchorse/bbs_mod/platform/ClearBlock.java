package mchorse.bbs_mod.platform;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A block that lets the light of the sky through. */
public abstract class ClearBlock extends Block
{
    public ClearBlock(Properties settings)
    {
        super(settings);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state)
    {
        return true;
    }
}
