package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Uuids;

public class ItemDropActionClip extends SpawnActionClip
{
    public final ValueBoolean consumeOwnership = new ValueBoolean("consume_ownership", true);

    public ItemDropActionClip()
    {
        this.add(this.consumeOwnership);
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        if (this.itemStack.get().isEmpty())
        {
            return;
        }

        ItemEntity entity = new ItemEntity(player.getEntityWorld(), 0D, 0D, 0D, this.itemStack.get().copy());

        entity.setToDefaultPickupDelay();

        if (!this.entityData.get().isEmpty())
        {
            NbtCompound data = this.data();
            data.remove("UUID");

            if (actor != null)
            {
                if (data.get("Owner", Uuids.INT_STREAM_CODEC).isPresent())
                {
                    data.put("Owner", Uuids.INT_STREAM_CODEC, actor.getUuid());
                }
                if (data.get("Thrower", Uuids.INT_STREAM_CODEC).isPresent())
                {
                    data.put("Thrower", Uuids.INT_STREAM_CODEC, actor.getUuid());
                }
            }

            ActionEntityData.restore(entity, data);
            entity.setStack(this.itemStack.get().copy());
        }

        this.place(entity, player, replay, tick);
        if (player.getRecordedSession().isFaithfulItems())
        {
            return;
        }
        if (player.getEntityWorld().spawnEntity(entity))
        {
            player.getRecordedSession().bind(this.recordedIdentity.get(), entity);
            if (this.consumeOwnership.get() && this.consumedItems.getStacks().isEmpty() && actor instanceof ActorEntity replayActor)
            {
                replayActor.getActorInventory().consume(this.itemStack.get());
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new ItemDropActionClip();
    }
}
