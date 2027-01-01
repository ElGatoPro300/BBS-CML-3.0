package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.platform.BlockEntities;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

public class PlaceBlockActionClip extends BlockActionClip
{
    public final ValueBlockState state = new ValueBlockState("state");
    public final ValueBoolean drop = new ValueBoolean("drop", false);
    public final ValueString blockEntityData = new ValueString("block_entity_data", "");

    public PlaceBlockActionClip()
    {
        super();

        this.add(this.state);
        this.add(this.drop);
        this.add(this.blockEntityData);
    }

    public void captureBlockEntity(ServerLevel world)
    {
        BlockEntity entity = world.getBlockEntity(new BlockPos(this.x.get(), this.y.get(), this.z.get()));

        if (entity != null)
        {
            this.blockEntityData.set(BlockEntities.save(entity, world.registryAccess()).toString());
        }
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        BlockPos pos = new BlockPos(this.x.get(), this.y.get(), this.z.get());

        if (this.state.get().getBlock() == Blocks.AIR)
        {
            player.level().destroyBlock(pos, this.drop.get());
        }
        else
        {
            player.level().setBlockAndUpdate(pos, this.state.get());
            this.placeOtherHalf(player.level(), pos, this.state.get());

            if (!this.blockEntityData.get().isEmpty())
            {
                try
                {
                    BlockEntity entity = BlockEntities.load(pos, this.state.get(), TagParser.parseTag(this.blockEntityData.get()), player.level().registryAccess());

                    if (entity != null)
                    {
                        player.level().setBlockEntity(entity);
                        entity.setChanged();
                    }
                }
                catch (CommandSyntaxException exception)
                {}
            }
        }
    }

    /**
     * A block of two halves (a door, a tall plant, a bed) is placed by the game in one go, with the second half put by the block itself when it is placed. The recording keeps the state of
     * the half that was placed (the lower one, the foot), so playing it back put only that one: the other half comes here.
     */
    private void placeOtherHalf(Level world, BlockPos pos, BlockState placed)
    {
        if (placed.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && placed.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER)
        {
            BlockPos upper = pos.above();

            if (world.getBlockState(upper).canBeReplaced() || world.getBlockState(upper).isAir())
            {
                world.setBlock(upper, placed.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
            }
        }
        else if (placed.getBlock() instanceof BedBlock && placed.hasProperty(BedBlock.PART) && placed.getValue(BedBlock.PART) == BedPart.FOOT)
        {
            BlockPos head = pos.relative(placed.getValue(BedBlock.FACING));

            if (world.getBlockState(head).canBeReplaced() || world.getBlockState(head).isAir())
            {
                world.setBlock(head, placed.setValue(BedBlock.PART, BedPart.HEAD), Block.UPDATE_ALL);
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new PlaceBlockActionClip();
    }
}
