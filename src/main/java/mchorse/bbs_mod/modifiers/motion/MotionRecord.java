package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.trail.IStateBlend;
import mchorse.bbs_mod.modifiers.trail.TimedHistory;

import java.util.function.ToDoubleBiFunction;

/**
 * What is known of the past of a form or an actor: what was drawn, and what was worked out for moments that were not. They are kept apart, as they are
 * not alike (the physics cannot be worked out): from one to the other a form that is still would seem to move. Memory only, one per form. Zero-UI.
 */
public final class MotionRecord<S>
{
    /** Longest gap between two drawn frames that is still one motion, in ticks. */
    private static final double MAX_GAP = 4D;
    /**
     * The same between two frames of a film for what was drawn to be enough: when it is dragged each frame can be a tick or more away from the last one, and what was
     * in between is not known. Playing, only under 20 frames in a second.
     */
    private static final double CLOSE = 0.99D;
    private static final int MAX_SAMPLES = 1024;
    /** Radians: with more of a turn between two frames it is not known how it went from one to the other, as after more than half a turn it seems to go backwards. */
    private static final double TELLS = Math.PI / 3D;

    private final TimedHistory<S> drawn = new TimedHistory<>(0D, MAX_GAP, MAX_SAMPLES);
    private final TimedHistory<S> evaluated = new TimedHistory<>(Double.MAX_VALUE, Double.MAX_VALUE, MAX_SAMPLES);
    private final IStateBlend<S> blend;
    /** How much something turned from one state to another, in radians. */
    private final ToDoubleBiFunction<S, S> turned;
    private S before;
    private S last;
    /** The last moment that was drawn after too much of a turn. */
    private double lost = Double.NEGATIVE_INFINITY;

    public MotionRecord(IStateBlend<S> blend, ToDoubleBiFunction<S, S> turned)
    {
        this.blend = blend;
        this.turned = turned;
    }

    /** @param window how far back what was drawn has to be kept, in ticks */
    public void draw(double time, S state, double window)
    {
        boolean again = this.isLast(time);

        /* A frame is noted more than once, as more is known of it: it is compared with the one before it */
        if (!again)
        {
            this.before = this.last;
            this.lost = time < this.lost ? Double.NEGATIVE_INFINITY : this.lost;
        }

        if (this.before != null && this.turned.applyAsDouble(this.before, state) > TELLS)
        {
            this.lost = time;
        }

        this.last = state;
        this.drawn.ensureWindow(window);
        this.drawn.record(time, state);
    }

    /** Adds a moment that was worked out; they come from the oldest to the newest. */
    public void evaluate(double time, S state)
    {
        this.evaluated.record(time, state);
    }

    /** Whether what was drawn will reach back to a moment once the present is drawn too, with frames that are close to each other and tell how it turned. */
    public boolean reaches(double start, double now)
    {
        return this.drawn.reaches(start, now) && this.drawn.isClose(start, now, CLOSE) && this.tells(start);
    }

    /** Whether the frames that were drawn since a moment are close enough to tell how it turned from one to the other. */
    public boolean tells(double start)
    {
        return this.lost <= start;
    }

    /** Whether the last thing that was drawn is the one of a moment: the time stands still there. */
    public boolean isLast(double time)
    {
        return !this.drawn.isEmpty() && this.drawn.lastTime() == time;
    }

    /** The first moment that was drawn without a gap up to now, or {@code now} when there is none. */
    public double firstDrawn(double now)
    {
        return this.drawn.isEmpty() ? now : Math.min(now, this.drawn.firstTime());
    }

    /** @return the last moment that was drawn for one just after it (the present of a frame that is not drawn yet), or the same moment */
    public double drawnTime(double time)
    {
        double last = this.drawn.isEmpty() ? time : this.drawn.lastTime();

        return time > last && time - last <= MAX_GAP ? last : time;
    }

    /** @param held see {@link MotionPast#at} */
    public S at(double time, boolean held, boolean evaluated)
    {
        return (evaluated ? this.evaluated : this.drawn).sample(time, held ? (a, b, t) -> t < 0.5D ? a : b : this.blend);
    }

    /** The present, or the last moment that is known before it while it was not drawn yet; {@code null} for none. */
    public S latest(double now, boolean evaluated)
    {
        TimedHistory<S> known = evaluated ? this.evaluated : this.drawn;

        return known.isEmpty() ? null : known.sample(Math.min(now, known.lastTime()), (a, b, t) -> t < 0.5D ? a : b);
    }

    public void clearDrawn()
    {
        this.drawn.clear();
        this.before = null;
        this.last = null;
        this.lost = Double.NEGATIVE_INFINITY;
    }

    public void clearEvaluated()
    {
        this.evaluated.clear();
    }

    public boolean isEmpty()
    {
        return this.drawn.isEmpty() && this.evaluated.isEmpty();
    }
}
