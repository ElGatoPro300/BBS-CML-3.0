package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.entity.EntitySpawnRequests;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.mixin.FishingBobberEntityAccessor;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;

/** Replays a successful launch using its original components and initial physics. */
public final class ProjectileActionClip extends SpawnActionClip
{
    @Override
    public void capture(Entity entity)
    {
        super.capture(entity);

        if (entity instanceof FishingBobberEntityAccessor fishing)
        {
            CompoundTag data = this.data();
            data.putInt("BBSLuck", fishing.bbs$getLuckBonus());
            data.putInt("BBSWaitReduction", fishing.bbs$getWaitTimeReductionTicks());
            this.entityData.set(data.toString());
        }
    }

    public boolean isFishingBobber()
    {
        return this.data().getString("id").equals("minecraft:fishing_bobber");
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        CompoundTag data = this.data();
        data.remove("UUID");
        data.remove("Owner");
        Entity entity;

        if (data.getString("id").equals("minecraft:fishing_bobber"))
        {
            entity = new FishingHook(player, player.level(), data.getIntOr("BBSLuck", 0), data.getIntOr("BBSWaitReduction", 0));
            ActionEntityData.restore(entity, data);
        }
        else
        {
            entity = EntityType.loadEntityRecursive(data, player.level(), EntitySpawnRequests.LOAD, value -> value);
        }

        if (!(entity instanceof Projectile projectile))
        {
            return;
        }

        projectile.setOwner(projectile instanceof FishingHook ? player : actor == null ? player : actor);
        this.place(projectile, player, replay, tick);
        if (player.level().addFreshEntity(projectile))
        {
            player.getRecordedSession().bind(this.recordedIdentity.get(), projectile);
        }
    }

    @Override
    protected Clip create()
    {
        return new ProjectileActionClip();
    }
}
