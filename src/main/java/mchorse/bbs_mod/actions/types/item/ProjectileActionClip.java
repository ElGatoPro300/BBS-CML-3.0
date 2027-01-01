package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.mixin.FishingBobberEntityAccessor;
import mchorse.bbs_mod.platform.FishingHooks;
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

        if (entity instanceof FishingHook hook)
        {
            CompoundTag data = this.data();
            data.putInt("BBSLuck", ((FishingBobberEntityAccessor) hook).bbs$getLuckBonus());
            data.putInt("BBSWaitReduction", FishingHooks.waitReduction(hook));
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
            entity = FishingHooks.create(player, player.serverLevel(), data.getInt("BBSLuck"), data.getInt("BBSWaitReduction"));
            entity.load(data);
        }
        else
        {
            entity = EntityType.loadEntityRecursive(data, player.serverLevel(), value -> value);
        }

        if (!(entity instanceof Projectile projectile))
        {
            return;
        }

        projectile.setOwner(projectile instanceof FishingHook ? player : actor == null ? player : actor);
        this.place(projectile, player, replay, tick);
        if (player.serverLevel().addFreshEntity(projectile))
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
