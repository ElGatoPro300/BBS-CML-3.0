package mchorse.bbs_mod.modifiers.trail;

import java.util.function.DoubleFunction;

/**
 * Where a copy gets the state it shows for a past time. In order: nothing when
 * the form did not exist yet ({@link Kind#HIDDEN}); the recorded history when it
 * covers the time ({@link Kind#HISTORY}: real IK and physics, continuous
 * playback, live forms, exports); otherwise a re-evaluation of the form at
 * that time ({@link Kind#RE_EVALUATED}: timeline jumps, the first ticks),
 * which is deterministic but cannot reproduce simulated state; a form without a
 * re-evaluation (live entities) hides the copy instead. Zero-UI.
 */
public final class TrailSampler<S>
{
    public enum Kind
    {
        HIDDEN,
        HISTORY,
        RE_EVALUATED
    }

    /** @param state {@code null} when {@link Kind#HIDDEN} */
    public record Sample<S>(Kind kind, S state)
    {
    }

    private final TrailHistory<S> history;
    private final IStateBlend<S> blend;
    private final DoubleFunction<S> reEvaluate;

    /**
     * @param reEvaluate evaluates the form at a time, or {@code null} when it cannot
     */
    public TrailSampler(TrailHistory<S> history, IStateBlend<S> blend, DoubleFunction<S> reEvaluate)
    {
        this.history = history;
        this.blend = blend;
        this.reEvaluate = reEvaluate;
    }

    /**
     * @param time      the time a copy represents
     * @param firstTick the first time the form existed (start of the replay, the morph)
     */
    public Sample<S> sample(double time, double firstTick)
    {
        if (time < firstTick)
        {
            return new Sample<>(Kind.HIDDEN, null);
        }

        S recorded = this.history.sample(time, this.blend);

        if (recorded != null)
        {
            return new Sample<>(Kind.HISTORY, recorded);
        }

        if (this.reEvaluate == null)
        {
            return new Sample<>(Kind.HIDDEN, null);
        }

        S state = this.reEvaluate.apply(time);

        return state == null ? new Sample<>(Kind.HIDDEN, null) : new Sample<>(Kind.RE_EVALUATED, state);
    }
}
