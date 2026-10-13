package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.values.EntityActionTarget;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class AttackActionClip extends ActionClip
{
    public final ValueFloat damage = new ValueFloat("damage", 0F);
    public final EntityActionTarget target = new EntityActionTarget("target");

    public AttackActionClip()
    {
        super();

        this.add(this.damage);
        this.add(this.target);
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        float damage = this.damage.get();

        if (damage <= 0F)
        {
            return;
        }

        this.applyPositionRotation(player, replay, tick);

        if (!this.target.type.get().isEmpty())
        {
            Entity victim = this.target.find(player, value -> true);

            if (victim != null)
            {
                BBSMod.getActions().changedEntity(victim);
                victim.hurtServer(player.level(), player.level().damageSources().mobAttack(actor == null ? player : actor), damage);
            }

            return;
        }

        double distance = 6D;
        HitResult blockHit = player.pick(distance, 1F, false);
        Vec3 origin = player.getEyePosition(1F);
        Vec3 rotation = player.getViewVector(1F);
        Vec3 direction = origin.add(rotation.x * distance, rotation.y * distance, rotation.z * distance);

        double newDistance = blockHit != null ? blockHit.getLocation().distanceToSqr(origin) : distance * distance;
        AABB box = player.getBoundingBox().expandTowards(rotation.scale(distance)).inflate(1, 1, 1);
        EntityHitResult enittyHit = ProjectileUtil.getEntityHitResult(actor == null ? player : actor, origin, direction, box, entity -> !entity.isSpectator() && entity.isPickable(), newDistance);

        if (enittyHit != null)
        {
            Entity entity = enittyHit.getEntity();

            if (entity != null)
            {
                ServerLevel serverWorld = player.level();
                BBSMod.getActions().changedEntity(entity);
                entity.hurtServer(serverWorld, serverWorld.damageSources().mobAttack(actor == null ? player : actor), damage);
            }
        }
    }

    @Override
    public void shift(double dx, double dy, double dz)
    {
        this.target.shift(dx, dy, dz);
    }

    @Override
    protected Clip create()
    {
        return new AttackActionClip();
    }
}
