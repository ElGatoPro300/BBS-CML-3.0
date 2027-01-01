package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Successful item-created entities, including boats, mobs and experience orbs. */
public final class SpawnEntityActionClip extends SpawnActionClip
{
    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        CompoundTag data = this.data();
        Entity entity = EntityType.loadEntityRecursive(data, player.serverLevel(), EntitySpawnReason.LOAD, value -> value);

        if (entity != null && !(entity instanceof Player))
        {
            this.place(entity, player, replay, tick);
            player.serverLevel().addFreshEntityWithPassengers(entity);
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
