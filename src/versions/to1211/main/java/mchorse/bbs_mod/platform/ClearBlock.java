package mchorse.bbs_mod.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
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
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos)
    {
        return true;
    }
}
