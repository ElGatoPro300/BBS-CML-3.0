package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.step.StepGroups;

import java.util.function.DoubleUnaryOperator;

/**
 * What the Step Interpolations hold of a form at one moment. Each part that moves by itself has its own: the place of the actor, the transforms, and each
 * bone. Zero-UI.
 *
 * @param timeline what changes the time of the form
 * @param now      the moment that is drawn
 */
public record MotionHolds(ModifierTimeline timeline, double now)
{
    /** Nothing is held. */
    public static final MotionHolds NONE = new MotionHolds(ModifierTimeline.NONE, 0D);

    /**
     * The place of the actor.
     *
     * @param wholeTicks whether it is moved once in a tick, so a hold is seen from the first tick after it starts
     */
    public DoubleUnaryOperator actor(boolean wholeTicks)
    {
        for (String channel : StepGroups.MOVEMENT_CHANNELS)
        {
            TimeTarget target = TimeTarget.channel(channel);

            if (this.timeline.covers(target, (float) this.now))
            {
                return (time) -> this.timeline.timeOf(target, (float) (wholeTicks ? Math.floor(time) : time));
            }
        }

        return null;
    }

    /** The transforms of the form, or {@code null} when they move all the time. */
    public DoubleUnaryOperator transforms()
    {
        return this.of(TimeTarget.TRANSFORMS);
    }

    /** A bone, or the whole form for {@code null}: its keyed pose or its animation; {@code null} when they move all the time. */
    public DoubleUnaryOperator pose(String bone)
    {
        DoubleUnaryOperator keyed = this.of(TimeTarget.pose(null, "", bone));

        return keyed == null ? this.of(TimeTarget.procedural("", bone)) : keyed;
    }

    private DoubleUnaryOperator of(TimeTarget target)
    {
        return !this.timeline.isEmpty() && this.timeline.covers(target, (float) this.now) ? (time) -> this.timeline.timeOf(target, (float) time) : null;
    }
}
