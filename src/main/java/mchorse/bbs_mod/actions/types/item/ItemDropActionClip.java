package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;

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

        ItemEntity entity = new ItemEntity(player.getServerWorld(), 0D, 0D, 0D, this.itemStack.get().copy());

        entity.setToDefaultPickupDelay();

        if (!this.entityData.get().isEmpty())
        {
            NbtCompound data = this.data();
            data.remove("UUID");

            if (actor != null)
            {
                if (data.containsUuid("Owner"))
                {
                    data.putUuid("Owner", actor.getUuid());
                }
                if (data.containsUuid("Thrower"))
                {
                    data.putUuid("Thrower", actor.getUuid());
                }
            }

            entity.readNbt(data);
            entity.setStack(this.itemStack.get().copy());
        }

        this.place(entity, player, replay, tick);
        if (player.getRecordedSession().isFaithfulItems())
        {
            return;
        }
        if (player.getWorld().spawnEntity(entity))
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
