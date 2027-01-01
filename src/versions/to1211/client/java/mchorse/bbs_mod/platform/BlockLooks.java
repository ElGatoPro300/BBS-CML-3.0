package mchorse.bbs_mod.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;

/** What a block does to the light and how it is drawn. */
public final class BlockLooks
{
    private BlockLooks()
    {}

    /** Whether it hides whatever is behind it. */
    public static boolean isSolid(BlockState state, BlockGetter world, BlockPos pos)
    {
        return state.isSolidRender(world, pos);
    }

    /** How much light it takes away. */
    public static int darkness(BlockState state, BlockGetter world, BlockPos pos)
    {
        return state.getLightDampening(world, pos);
    }

    /** How much light is lost from a block to the one next to it. */
    public static int darkness(BlockGetter world, BlockState from, BlockPos fromPos, BlockState to, BlockPos toPos, Direction direction)
    {
        return LightEngine.getLightBlockInto(world, from, fromPos, to, toPos, direction, darkness(to, world, toPos));
    }

    /** Whether only the renderer of its block entity draws it. */
    public static boolean isDrawnByEntity(BlockState state)
    {
        return state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED;
    }
}
