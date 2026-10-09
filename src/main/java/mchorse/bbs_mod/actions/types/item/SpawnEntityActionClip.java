package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;

/** Successful item-created entities, including boats, mobs and experience orbs. */
public final class SpawnEntityActionClip extends SpawnActionClip
{
    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        NbtCompound data = this.data();
        Entity entity = EntityType.loadEntityWithPassengers(data, player.getServerWorld(), SpawnReason.LOAD, value -> value);

        if (entity != null && !(entity instanceof PlayerEntity))
        {
            this.place(entity, player, replay, tick);
            player.getServerWorld().spawnEntityAndPassengers(entity);
            if (!entity.isRemoved())
            {
                player.getRecordedSession().bind(this.recordedIdentity.get(), entity);
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new SpawnEntityActionClip();
    }
}
