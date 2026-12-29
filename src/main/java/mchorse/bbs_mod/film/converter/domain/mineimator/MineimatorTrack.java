package mchorse.bbs_mod.film.converter.domain.mineimator;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The values of a timeline at a frame. */
final class MineimatorTrack
{
    private static final Map<MineimatorValue, Object> TABLE = new EnumMap<>(MineimatorValue.class);

    private final List<MineimatorKeyframe> keyframes;
    /** What does not change with the time. */
    private final Map<MineimatorValue, Object> fixed;
    private final Map<MineimatorValue, Object> current = new EnumMap<>(MineimatorValue.class);
    private final Set<MineimatorValue> animated = EnumSet.noneOf(MineimatorValue.class);
    private double start;
    private double frame;

    static
    {
        for (MineimatorValue value : MineimatorValue.values())
        {
            TABLE.put(value, value.fallback == null ? "" : value.fallback);
        }
    }

    MineimatorTrack(MineimatorTimeline timeline)
    {
        this.keyframes = timeline.keyframes();
        this.fixed = new EnumMap<>(TABLE);
        this.fixed.putAll(timeline.defaults());

        for (MineimatorKeyframe keyframe : this.keyframes)
        {
            this.animated.addAll(keyframe.values().keySet());
        }

        /* The place in the defaults is only where the next keyframe would go */
        if (this.keyframes.isEmpty() && timeline.parent() != null && timeline.partOf() == null)
        {
            for (int i = 0; i < 3; i++)
            {
                this.fixed.put(MineimatorValue.POS_X.axis(i), 0D);
            }
        }

        this.current.putAll(this.fixed);
    }

    boolean isAnimated()
    {
        return this.keyframes.size() > 1;
    }

    /** Whether some keyframe or the timeline itself gives another value than the usual one. */
    boolean uses(MineimatorValue value)
    {
        return this.animated.contains(value) || !this.fixed.get(value).equals(TABLE.get(value));
    }

    /** Whether it is the same in all the film. */
    boolean isFixed(MineimatorValue value)
    {
        return this.keyframes.stream().map((keyframe) -> keyframe.values().getOrDefault(value, this.fixed.get(value))).distinct().count() <= 1;
    }

    void evaluate(double frame)
    {
        this.frame = frame;

        if (this.keyframes.isEmpty())
        {
            return;
        }

        int next = 0;

        while (next < this.keyframes.size() && this.keyframes.get(next).frame() <= frame)
        {
            next += 1;
        }

        MineimatorKeyframe a = this.keyframes.get(Math.max(0, next - 1));
        MineimatorKeyframe b = this.keyframes.get(Math.min(next, this.keyframes.size() - 1));
        this.start = a.frame();

        double progress = a == b || next == 0 ? 0D : a.easing().at((frame - a.frame()) / (b.frame() - a.frame()));

        for (MineimatorValue value : this.animated)
        {
            this.current.put(value, this.blend(value, a, b, progress));
        }
    }

    private Object blend(MineimatorValue value, MineimatorKeyframe a, MineimatorKeyframe b, double progress)
    {
        Object first = a.values().getOrDefault(value, this.fixed.get(value));

        if (progress == 0D || value.kind == MineimatorValue.Kind.HOLD || value.kind == MineimatorValue.Kind.TEXT)
        {
            return first;
        }

        double from = (Double) first;
        double to = (Double) b.values().getOrDefault(value, this.fixed.get(value));

        if (value.kind == MineimatorValue.Kind.COLOR)
        {
            return (double) MineimatorMath.mix((int) from, (int) to, Math.max(0D, Math.min(1D, progress)));
        }

        return from + (to - from) * progress;
    }

    /** The frame of the last keyframe, or of the first one before it. */
    double getStart()
    {
        return this.start;
    }

    /** Whether it got to a keyframe with this frame, and was not already there when the film started. */
    boolean isAtKeyframe()
    {
        return this.start > 0D && this.start <= this.frame && this.start > this.frame - 1D;
    }

    double get(MineimatorValue value)
    {
        return (Double) this.current.get(value);
    }

    String text(MineimatorValue value)
    {
        return (String) this.current.get(value);
    }
}
