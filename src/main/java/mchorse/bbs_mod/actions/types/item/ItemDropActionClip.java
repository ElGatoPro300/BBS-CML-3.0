package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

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

        ItemEntity entity = new ItemEntity(player.level(), 0D, 0D, 0D, this.itemStack.get().copy());

        entity.setDefaultPickUpDelay();

        if (!this.entityData.get().isEmpty())
        {
            CompoundTag data = this.data();
            data.remove("UUID");

            if (actor != null)
            {
                if (data.read("Owner", UUIDUtil.CODEC).isPresent())
                {
                    data.store("Owner", UUIDUtil.CODEC, actor.getUUID());
                }
                if (data.read("Thrower", UUIDUtil.CODEC).isPresent())
                {
                    data.store("Thrower", UUIDUtil.CODEC, actor.getUUID());
                }
            }

            ActionEntityData.restore(entity, data);
            entity.setItem(this.itemStack.get().copy());
        }

        this.place(entity, player, replay, tick);
        if (player.getRecordedSession().isFaithfulItems())
        {
            return;
        }
        if (player.level().addFreshEntity(entity))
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
