package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.mixin.FishingBobberEntityAccessor;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;

/** Replays a successful launch using its original components and initial physics. */
public final class ProjectileActionClip extends SpawnActionClip
{
    @Override
    public void capture(Entity entity)
    {
        super.capture(entity);

        if (entity instanceof FishingBobberEntityAccessor fishing)
        {
            NbtCompound data = this.data();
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
        NbtCompound data = this.data();
        data.remove("UUID");
        data.remove("Owner");
        Entity entity;

        if (data.getString("id").equals("minecraft:fishing_bobber"))
        {
            entity = new FishingBobberEntity(player, player.getEntityWorld(), data.getInt("BBSLuck", 0), data.getInt("BBSWaitReduction", 0));
            ActionEntityData.restore(entity, data);
        }
        else
        {
            entity = EntityType.loadEntityWithPassengers(data, player.getEntityWorld(), SpawnReason.LOAD, value -> value);
        }

        if (!(entity instanceof ProjectileEntity projectile))
        {
            return;
        }

        projectile.setOwner(projectile instanceof FishingBobberEntity ? player : actor == null ? player : actor);
        this.place(projectile, player, replay, tick);
        if (player.getEntityWorld().spawnEntity(projectile))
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
