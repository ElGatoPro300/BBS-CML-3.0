package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.MountLink;
import mchorse.bbs_mod.film.replays.MountTracks;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.platform.EntityLinks;
import mchorse.bbs_mod.platform.Spawning;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import io.netty.util.collection.IntObjectMap;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Puts the riders of a film on their mounts: which entity rides which is read from the mount
 * tracks of the replays, the rider follows the mount where it was recorded relative to it, and
 * the mob that is drawn for the rider is made to ride the mob of the mount, so the game draws
 * the sitting pose and the riding animations.
 */
public final class MorphMountSync
{
    /** The seat of each mob that sits alone: an entity that is never in the world, so the game draws the mob sitting. */
    /* Weak values: the seat holds its rider as a passenger, and a strong value would keep the rider (the key) alive; the rider holds its seat as its vehicle */
    private static final Map<Entity, WeakReference<Entity>> SEATS = new WeakHashMap<>();

    private MorphMountSync()
    {}

    /** Reads the tracks at the tick and tells each entity what it rides, who rides it and whether it sits alone. */
    public static void assignMountTargets(IntObjectMap<IEntity> entities, List<Replay> replays, int ticks)
    {
        for (IEntity entity : entities.values())
        {
            if (entity != null)
            {
                entity.setMountTarget(null);
                entity.setRiderTarget(null);
                entity.setSitting(false);
            }
        }

        for (int i = 0; i < replays.size(); i++)
        {
            IEntity rider = entities.get(i);
            Replay replay = CollectionUtils.getSafe(replays, i);

            if (rider == null || replay == null)
            {
                continue;
            }

            MountLink riding = MountTracks.resolveRiding(replays, i, replay.getTick(ticks));

            if (!riding.active)
            {
                continue;
            }

            if (riding.replay < 0)
            {
                rider.setSitting(true);

                continue;
            }

            IEntity vehicle = entities.get(riding.replay);

            if (vehicle != null)
            {
                rider.setMountTarget(vehicle);
                vehicle.setRiderTarget(rider);
            }
        }

        for (int i = 0; i < replays.size(); i++)
        {
            IEntity mount = entities.get(i);
            Replay replay = CollectionUtils.getSafe(replays, i);

            if (mount == null || replay == null)
            {
                continue;
            }

            MountLink ridden = MountTracks.riddenAt(replay, replay.getTick(ticks));

            if (!ridden.active || ridden.replay < 0)
            {
                continue;
            }

            IEntity rider = entities.get(ridden.replay);
            Replay riderReplay = CollectionUtils.getSafe(replays, ridden.replay);

            if (rider == null || riderReplay == null)
            {
                continue;
            }

            MountLink riderRiding = MountTracks.resolveRiding(replays, ridden.replay, riderReplay.getTick(ticks));

            /* A link on the mount is ignored when the rider does not ride, and when another mount carries it */
            if (!riderRiding.active || (riderRiding.replay >= 0 && riderRiding.replay != i))
            {
                continue;
            }

            if (rider.getMountTarget() == null)
            {
                rider.setMountTarget(mount);
            }

            mount.setRiderTarget(rider);
        }

        for (IEntity entity : entities.values())
        {
            if (entity != null && entity.getForm() instanceof MobForm mobForm && mobForm.getRenderer() instanceof MobFormRenderer renderer)
            {
                renderer.getRenderEntity();
            }
        }
    }

    /** The rider follows its mount: where it was recorded relative to the mount, turned with the mount. */
    public static void syncMountedState(IntObjectMap<IEntity> entities, List<Replay> replays, int ticks)
    {
        for (int i = 0; i < replays.size(); i++)
        {
            IEntity rider = entities.get(i);
            Replay replay = CollectionUtils.getSafe(replays, i);

            if (rider == null || replay == null || rider.getMountTarget() == null)
            {
                continue;
            }

            IEntity vehicle = rider.getMountTarget();
            int replayTick = replay.getTick(ticks);
            MountLink riding = MountTracks.resolveRiding(replays, i, replayTick);
            Replay vehicleReplay = riding.active && riding.replay >= 0 ? CollectionUtils.getSafe(replays, riding.replay) : null;

            if (vehicleReplay == null)
            {
                continue;
            }

            applyRiding(getRenderedEntity(rider), rider);
            syncMountedPosition(replay, vehicleReplay.keyframes, replayTick, rider, vehicle);
            syncMountedRotation(replay.keyframes, replayTick, rider, vehicle);

            rider.setVelocity(0F, 0F, 0F);
            rider.setSprinting(false);
            zeroLimbAnimator(rider);
        }
    }

    /** Makes the mob drawn for the entity ride the mob drawn for its mount, or step down when it rides nothing. */
    public static void applyRiding(Entity rider, IEntity source)
    {
        if (rider == null || source == null)
        {
            return;
        }

        IEntity mountTarget = source.getMountTarget();

        if (mountTarget == null)
        {
            sitOnSeat(rider, source.isSitting());

            return;
        }

        Entity vehicle = getRenderedEntity(mountTarget);

        /* A mount that is not drawn as a mob cannot be ridden by the game: the rider still sits */
        if (vehicle == null)
        {
            sitOnSeat(rider, true);

            return;
        }

        if (rider.getVehicle() != vehicle)
        {
            rider.stopRiding();
            EntityLinks.ride(rider, vehicle, true);
        }

        rider.setDeltaMovement(0D, 0D, 0D);
        rider.setSprinting(false);
        rider.fallDistance = 0F;

        if (rider instanceof LivingEntity living && living.walkAnimation instanceof LimbAnimatorAccessor accessor)
        {
            accessor.setPrevSpeed(0F);
            accessor.setSpeed(0F);
        }
    }

    /** A mob that sits with nothing under it is drawn sitting too, on a seat that is not there; one that does not sit gets up. */
    private static void sitOnSeat(Entity rider, boolean sit)
    {
        Entity seat = sit ? seatOf(rider) : null;

        if (seat != null)
        {
            if (rider.getVehicle() != seat)
            {
                rider.stopRiding();
                EntityLinks.ride(rider, seat, true);
            }
        }
        else if (rider.isPassenger())
        {
            rider.stopRiding();
        }
    }

    private static Entity seatOf(Entity rider)
    {
        WeakReference<Entity> reference = SEATS.get(rider);
        Entity seat = reference == null ? null : reference.get();

        if (seat == null)
        {
            seat = Spawning.create(EntityType.ARMOR_STAND, rider.level());
            SEATS.put(rider, new WeakReference<>(seat));
        }

        return seat;
    }

    public static Entity getRenderedEntity(IEntity entity)
    {
        if (entity != null && entity.getForm() instanceof MobForm mobForm && mobForm.getRenderer() instanceof MobFormRenderer renderer)
        {
            return renderer.getRenderEntity();
        }

        return null;
    }

    public static void zeroLimbAnimator(IEntity entity)
    {
        if (entity != null && entity.getLimbAnimator() instanceof LimbAnimatorAccessor accessor)
        {
            accessor.setPrevSpeed(0F);
            accessor.setSpeed(0F);
        }
    }

    private static void syncMountedPosition(Replay rider, ReplayKeyframes vehicleKeyframes, int replayTick, IEntity riderEntity, IEntity vehicle)
    {
        ReplayKeyframes riderKeyframes = rider.keyframes;
        float anchorTick = resolveRidingAnchorTick(riderKeyframes.get(MountTracks.RIDING), replayTick);

        if (anchorTick < 0F)
        {
            return;
        }

        double worldOffsetX = riderKeyframes.x.interpolate(anchorTick) - vehicleKeyframes.x.interpolate(anchorTick);
        double worldOffsetY = riderKeyframes.y.interpolate(anchorTick) - vehicleKeyframes.y.interpolate(anchorTick);
        double worldOffsetZ = riderKeyframes.z.interpolate(anchorTick) - vehicleKeyframes.z.interpolate(anchorTick);

        float anchorBodyYaw = vehicleKeyframes.bodyYaw.interpolate(anchorTick).floatValue();
        double[] local = worldOffsetToLocal(worldOffsetX, worldOffsetZ, anchorBodyYaw);
        double[] currentOffset = localOffsetToWorld(local[0], local[1], vehicle.getBodyYaw());
        double[] prevOffset = localOffsetToWorld(local[0], local[1], vehicle.getPrevBodyYaw());

        riderEntity.setPosition(vehicle.getX() + currentOffset[0], vehicle.getY() + worldOffsetY, vehicle.getZ() + currentOffset[1]);
        riderEntity.setPrevX(vehicle.getPrevX() + prevOffset[0]);
        riderEntity.setPrevY(vehicle.getPrevY() + worldOffsetY);
        riderEntity.setPrevZ(vehicle.getPrevZ() + prevOffset[1]);
    }

    /**
     * The body of the rider follows the mount; the head and the pitch of the rider stay on what
     * was recorded. The head of the mount locks to its body and its pitch follows the rider.
     */
    private static void syncMountedRotation(ReplayKeyframes riderKeyframes, int replayTick, IEntity rider, IEntity vehicle)
    {
        float riderHeadYaw = riderKeyframes.headYaw.interpolate(replayTick).floatValue();
        float riderPrevHeadYaw = riderKeyframes.headYaw.interpolate(replayTick - 1).floatValue();
        float riderPitch = riderKeyframes.pitch.interpolate(replayTick).floatValue();
        float riderPrevPitch = riderKeyframes.pitch.interpolate(replayTick - 1).floatValue();
        float bodyYaw = vehicle.getBodyYaw();
        float prevBodyYaw = vehicle.getPrevBodyYaw();

        rider.setBodyYaw(bodyYaw);
        rider.setPrevBodyYaw(prevBodyYaw);
        rider.setYaw(bodyYaw);
        rider.setPrevYaw(prevBodyYaw);
        rider.setHeadYaw(riderHeadYaw);
        rider.setPrevHeadYaw(riderPrevHeadYaw);
        rider.setPitch(riderPitch);
        rider.setPrevPitch(riderPrevPitch);

        vehicle.setHeadYaw(bodyYaw);
        vehicle.setPrevHeadYaw(prevBodyYaw);
        vehicle.setPitch(riderPitch);
        vehicle.setPrevPitch(riderPrevPitch);
    }

    /**
     * The tick of the latest keyframe at or before the current tick where the rider rides: the
     * offset to the mount is taken there, so it does not shift on every keyframe of the track.
     */
    private static float resolveRidingAnchorTick(Object channel, int replayTick)
    {
        float anchorTick = -1F;

        if (!(channel instanceof KeyframeChannel<?> keyframes))
        {
            return anchorTick;
        }

        for (Keyframe<?> keyframe : keyframes.getKeyframes())
        {
            if (keyframe.getTick() > replayTick)
            {
                break;
            }

            if (keyframe.getValue() instanceof Double value && value != 0D)
            {
                anchorTick = keyframe.getTick();
            }
        }

        return anchorTick;
    }

    /** Entities face (-sin(yaw), 0, cos(yaw)): a world offset becomes right and forward of the mount. */
    private static double[] worldOffsetToLocal(double worldX, double worldZ, float bodyYaw)
    {
        float rad = bodyYaw * Mth.DEG_TO_RAD;
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);

        return new double[] {worldX * cos + worldZ * sin, -worldX * sin + worldZ * cos};
    }

    private static double[] localOffsetToWorld(double localRight, double localForward, float bodyYaw)
    {
        float rad = bodyYaw * Mth.DEG_TO_RAD;
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);

        return new double[] {localRight * cos - localForward * sin, localRight * sin + localForward * cos};
    }
}
