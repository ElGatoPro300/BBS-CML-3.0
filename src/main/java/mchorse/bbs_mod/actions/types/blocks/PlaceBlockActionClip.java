package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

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

    public void captureBlockEntity(ServerWorld world)
    {
        BlockEntity entity = world.getBlockEntity(new BlockPos(this.x.get(), this.y.get(), this.z.get()));

        if (entity != null)
        {
            this.blockEntityData.set(entity.createNbtWithIdentifyingData(world.getRegistryManager()).toString());
        }
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        BlockPos pos = new BlockPos(this.x.get(), this.y.get(), this.z.get());

        if (this.state.get().getBlock() == Blocks.AIR)
        {
            player.getEntityWorld().breakBlock(pos, this.drop.get());
        }
        else
        {
            player.getEntityWorld().setBlockState(pos, this.state.get());
            this.placeOtherHalf(player.getEntityWorld(), pos, this.state.get());

            if (!this.blockEntityData.get().isEmpty())
            {
                try
                {
                    BlockEntity entity = BlockEntity.createFromNbt(pos, this.state.get(), StringNbtReader.readCompound(this.blockEntityData.get()), player.getEntityWorld().getRegistryManager());

                    if (entity != null)
                    {
                        player.getEntityWorld().addBlockEntity(entity);
                        entity.markDirty();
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
    private void placeOtherHalf(World world, BlockPos pos, BlockState placed)
    {
        if (placed.contains(Properties.DOUBLE_BLOCK_HALF) && placed.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER)
        {
            BlockPos upper = pos.up();

            if (world.getBlockState(upper).isReplaceable() || world.getBlockState(upper).isAir())
            {
                world.setBlockState(upper, placed.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
            }
        }
        else if (placed.getBlock() instanceof BedBlock && placed.contains(BedBlock.PART) && placed.get(BedBlock.PART) == BedPart.FOOT)
        {
            BlockPos head = pos.offset(placed.get(BedBlock.FACING));

            if (world.getBlockState(head).isReplaceable() || world.getBlockState(head).isAir())
            {
                world.setBlockState(head, placed.with(BedBlock.PART, BedPart.HEAD), Block.NOTIFY_ALL);
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new PlaceBlockActionClip();
    }
}
