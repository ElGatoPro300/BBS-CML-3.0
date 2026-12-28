package mchorse.bbs_mod.camera.clips;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

public class CameraClipContext extends ClipContext<CameraClip, Position>
{
    /** Ticks under which the actors are considered to be in the present. */
    private static final double PRESENT = 1E-4D;

    public IntObjectMap<IEntity> entities = new IntObjectHashMap<>();

    /** Where the {@link #entities} were. Without it the clips only follow their present. */
    public ActorHistory history;

    /** How many ticks ago the actors are followed, see {@link #applyUnderneathAt}. */
    private double actorLag;
    private float liveTransition;

    private Position lastPosition = new Position();
    private Map<Clip, Position> snapshots = new HashMap<>();
    private boolean captureSnapshots;

    public void captureSnapshots()
    {
        this.captureSnapshots = true;
    }

    public Map<Clip, Position> getSnapshots()
    {
        return this.snapshots;
    }

    @Override
    public ClipContext setup(int ticks, int relativeTick, float transition, int currentLayer)
    {
        this.snapshots.clear();
        this.actorLag = 0D;
        this.liveTransition = transition;

        return super.setup(ticks, relativeTick, transition, currentLayer);
    }

    /** Whether the clips are being evaluated for another time than the one shown. */
    public boolean isPast()
    {
        return Math.abs(this.actorLag) > PRESENT;
    }

    /** Where to follow the actor of the replay at the index, {@code null} when there isn't one. */
    public ActorPose getActor(int index)
    {
        IEntity entity = index < 0 ? null : this.entities.get(index);

        if (entity == null)
        {
            return null;
        }

        if (!this.isPast())
        {
            return ActorPose.live(entity, this.transition);
        }

        ActorPose pose = this.history == null ? null : this.history.sample(index, this.actorLag, this.liveTransition);

        return pose == null ? ActorPose.live(entity, this.liveTransition) : pose;
    }

    @Override
    public boolean applyUnderneathAt(int ticks, float transition, Position position)
    {
        double lag = this.actorLag;

        this.actorLag += (double) this.ticks - ticks + this.transition - transition;

        try
        {
            return super.applyUnderneathAt(ticks, transition, position);
        }
        finally
        {
            this.actorLag = lag;
        }
    }

    @Override
    public boolean applyUnderneath(int ticks, float transition, Position position, Predicate<Clip> filter)
    {
        boolean capture = this.captureSnapshots;

        if (capture) this.captureSnapshots = false;

        boolean result = super.applyUnderneath(ticks, transition, position, filter);

        if (capture) this.captureSnapshots = true;

        return result;
    }

    @Override
    public boolean apply(Clip clip, Position position)
    {
        if (clip instanceof CameraClip)
        {
            this.currentLayer = clip.layer.get();
            this.relativeTick = this.ticks - clip.tick.get();

            ((CameraClip) clip).apply(this, position);

            if (this.captureSnapshots)
            {
                Position snapshot = new Position();

                snapshot.copy(position);
                this.snapshots.put(clip, snapshot);
            }

            double dx = position.point.x - this.lastPosition.point.x;
            double dy = position.point.y - this.lastPosition.point.y;
            double dz = position.point.z - this.lastPosition.point.z;

            if (Double.isNaN(this.distance))
            {
                this.distance = 0;
            }

            this.velocity = Math.sqrt(dx * dx + dy * dy + dz * dz);
            this.distance += this.velocity;

            this.lastPosition.copy(position);

            this.count += 1;

            return true;
        }

        return false;
    }

    public void shutdown()
    {
        try
        {
            if (this.clips == null)
            {
                return;
            }

            for (Clip clip : this.clips.get())
            {
                if (clip instanceof CameraClip cameraClip)
                {
                    cameraClip.shutdown(this);
                }
            }
        }
        finally
        {
            this.runtimeData.clear();
        }
    }
}
