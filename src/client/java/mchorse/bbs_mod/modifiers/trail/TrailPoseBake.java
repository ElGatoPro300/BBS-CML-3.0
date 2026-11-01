package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.BakedPose;
import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import java.util.Collection;
import java.util.List;

/**
 * Baked bone poses of one model form for the Trail copies: while the form is
 * armed, the pose the renderer ends up with (animation, pose, IK and physics
 * already solved) is recorded once per frame by the time it represents, and the
 * copies read it back at the time they show instead of simulating again. Lives
 * in the form's renderer, in memory only, bounded by the Trail's window; it is
 * emptied as soon as the form has no Trail to feed.
 */
public final class TrailPoseBake
{
    /** Longest gap between two recorded frames that still counts as one range (ticks). */
    private static final double MAX_GAP = 4D;
    private static final int MAX_SAMPLES = 4096;

    private final TimedHistory<BakedPose> history = new TimedHistory<>(0D, MAX_GAP, MAX_SAMPLES);
    private double armedTime = Double.NaN;

    /** The next draw of the form records its pose as the pose of {@code time}. */
    public void arm(double time, double window)
    {
        this.history.ensureWindow(window + 2D);
        this.armedTime = time;
    }

    public void disarm()
    {
        this.armedTime = Double.NaN;
    }

    public boolean isArmed()
    {
        return !Double.isNaN(this.armedTime);
    }

    /** Called by the renderer after the solvers; records once per arming. */
    public void record(Collection<ModelGroup> groups)
    {
        this.record(groups, List.of());
    }

    /** Same for a model with bones instead of groups (BOBJ). */
    public void record(Collection<ModelGroup> groups, Collection<BOBJBone> bones)
    {
        this.record(groups, bones, EntityAngleOffsets.NONE);
    }

    /** @param offsets what the film modifiers added to the angles of the entity in this draw */
    public void record(Collection<ModelGroup> groups, Collection<BOBJBone> bones, EntityAngleOffsets offsets)
    {
        if (this.isArmed())
        {
            this.history.record(this.armedTime, BakedPose.capture(groups, bones, offsets));
            this.armedTime = Double.NaN;
        }
    }

    /** The baked pose at {@code time}, or {@code null} when the history does not reach it. */
    public BakedPose at(double time)
    {
        return this.history.sample(time, BakedPose::blend);
    }

    /** The baked pose at {@code time}, or the newest one when {@code time} is the present of a frame that has not recorded yet. */
    public BakedPose atPresent(double time)
    {
        return this.history.sampleOrLatest(time, BakedPose::blend, MAX_GAP);
    }

    /** Drops everything (the form has no Trail any more). */
    public void clear()
    {
        this.history.clear();
        this.armedTime = Double.NaN;
    }

    public boolean isEmpty()
    {
        return this.history.isEmpty();
    }
}
