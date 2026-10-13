package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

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
            this.blockEntityData.set(entity.saveWithFullMetadata(world.registryAccess()).toString());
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

            if (!this.blockEntityData.get().isEmpty())
            {
                try
                {
                    BlockEntity entity = BlockEntity.loadStatic(pos, this.state.get(), TagParser.parseCompoundFully(this.blockEntityData.get()), player.level().registryAccess());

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

    @Override
    protected Clip create()
    {
        return new PlaceBlockActionClip();
    }
}
