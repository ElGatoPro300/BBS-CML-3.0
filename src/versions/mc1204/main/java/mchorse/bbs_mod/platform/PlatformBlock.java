package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.api.events.ModelBlockPickCallback;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A block that is told when it is picked and used, unless {@link ModelBlockPickCallback} says it cannot be picked. */
public abstract class PlatformBlock extends Block
{
    public PlatformBlock(Properties settings)
    {
        super(settings);
    }

    /** @return what picking the block gives, or {@code null} for the item of the block */
    protected abstract ItemStack onPick(BlockGetter world, BlockPos pos);

    /** The block was used, whatever the hand holds. */
    protected abstract InteractionResult onUse(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit);

    @Override
    public ItemStack getCloneItemStack(LevelReader world, BlockPos pos, BlockState state)
    {
        if (!ModelBlockPickCallback.EVENT.invoker().allowPick(world, pos))
        {
            return ItemStack.EMPTY;
        }

        ItemStack stack = this.onPick(world, pos);

        return stack == null ? super.getCloneItemStack(world, pos, state) : stack;
    }

    @Override
    public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit)
    {
        return hand == InteractionHand.MAIN_HAND ? this.onUse(state, world, pos, player, hit) : super.use(state, world, pos, player, hand, hit);
    }

    /** Breaking or stepping on the block makes no particles of it. */
    public static Properties withoutParticles(Properties settings)
    {
        return settings.noTerrainParticles();
    }
}
