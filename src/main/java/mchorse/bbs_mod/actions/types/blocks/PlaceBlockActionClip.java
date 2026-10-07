package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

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

    @Override
    protected Clip create()
    {
        return new PlaceBlockActionClip();
    }
}
