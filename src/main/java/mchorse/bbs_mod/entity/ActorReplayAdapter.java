package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.MCEntity;

import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Vec3d;

/** Server-authoritative sampling; recorded motion is not integrated a second time by vanilla. */
public final class ActorReplayAdapter
{
    private ActorReplayAdapter()
    {}

    public static void apply(ActorEntity actor, Replay replay, int tick, boolean playing)
    {
        actor.setReplayDriven(true);
        actor.setReplayInteractions(playing && !replay.faithfulItems.get());

        if (!actor.isAlive() || actor.isRemoved())
        {
            actor.setReplayInteractions(false);
            return;
        }

        int localTick = replay.getTick(tick);
        boolean continuous = actor.getPlaybackState().sample(tick, localTick) && playing;
        MCEntity entity = actor.getWrappingEntity();

        if (continuous)
        {
            actor.move(MovementType.SELF, new Vec3d(
                replay.keyframes.x.interpolate(localTick) - actor.getX(),
                replay.keyframes.y.interpolate(localTick) - actor.getY(),
                replay.keyframes.z.interpolate(localTick) - actor.getZ()));

            if (!actor.isAlive() || actor.isRemoved())
            {
                actor.setReplayInteractions(false);
                return;
            }
        }

        int hurtTime = actor.hurtTime;

        replay.keyframes.apply(localTick, entity);
        ActorInvulnerabilityTrack.applyDefault(actor, replay);
        actor.hurtTime = hurtTime;
        entity.setRecordedHurtTimer(replay.keyframes.damage.interpolate(localTick).intValue());
        actor.updateAnimationPose();
        actor.getActorInventory().seedEquipment(actor);

        if (!continuous)
        {
            entity.setPrevX(entity.getX());
            entity.setPrevY(entity.getY());
            entity.setPrevZ(entity.getZ());
            entity.setPrevYaw(entity.getYaw());
            entity.setPrevHeadYaw(entity.getHeadYaw());
            entity.setPrevBodyYaw(entity.getBodyYaw());
            entity.setPrevPitch(entity.getPitch());
        }

        actor.syncPlayerAnimation();
    }
}
