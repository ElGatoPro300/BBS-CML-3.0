package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.trail.IStateBlend;
import mchorse.bbs_mod.modifiers.trail.TimedHistory;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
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
    /** Ticks: what was worked out this close, on both sides of a moment, tells that moment too. It is how far apart they are looked at ({@link MotionTrack}). */
    private static final double NEAR = 0.25D;
    /** Blocks: with more than this from one to the other it could have been a jump, and what is in between is not known. */
    private static final double JUMP = 1D;
    private static final double EPSILON = 1.0E-6D;
    /** How many answers are kept: the forms of an actor ask for the same moments. */
    private static final int MAX_KNOWN = 256;
    /** Ticks: a moment this little after what was drawn last is still that one. */
    private static final double LATE = 1D;

    private record Question(double time, boolean held, boolean evaluated)
    {}
    /** Radians: with more of a turn between two frames it is not known how it went from one to the other, as after more than half a turn it seems to go backwards. */
    private static final double TELLS = Math.PI / 3D;

    private final TimedHistory<S> drawn = new TimedHistory<>(0D, MAX_GAP, MAX_SAMPLES);
    private final TreeMap<Double, S> evaluated = new TreeMap<>();
    private final Map<Question, S> known = new HashMap<>();
    private final IStateBlend<S> blend;
    /** How much something turned from one state to another, in radians. */
    private final ToDoubleBiFunction<S, S> turned;
    /** How far something went from one state to another, in blocks. */
    private final ToDoubleBiFunction<S, S> moved;
    private S before;
    private S last;
    /** The last moment that was drawn after too much of a turn. */
    private double lost = Double.NEGATIVE_INFINITY;

    public MotionRecord(IStateBlend<S> blend, ToDoubleBiFunction<S, S> turned, ToDoubleBiFunction<S, S> moved)
    {
        this.blend = blend;
        this.turned = turned;
        this.moved = moved;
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
        this.known.clear();
    }

    /** Adds a moment that was worked out, in any order. */
    public void evaluate(double time, S state)
    {
        this.evaluated.put(time, state);
        this.known.clear();
    }

    /**
     * What was worked out for a moment since the last frame goes with what was drawn, before the next one is. Not for what cannot be worked out as it is drawn: the last frame goes on being the last
     * thing that is known of it.
     */
    public void join(double time)
    {
        S state = this.evaluated.get(time);

        if (state != null && !this.drawn.isEmpty() && time > this.drawn.lastTime())
        {
            this.draw(time, state, 0D);
        }
    }

    /** The last moment that was drawn, or not a number when there is none. */
    public double lastDrawn()
    {
        return this.drawn.lastTime();
    }

    /** Whether this very moment was worked out. */
    public boolean hasEvaluated(double time)
    {
        return this.evaluated.containsKey(time);
    }

    /** Whether what was worked out for other moments tells this one. */
    public boolean isEvaluated(double time)
    {
        Map.Entry<Double, S> before = this.evaluated.floorEntry(time + EPSILON);

        if (before == null)
        {
            return false;
        }

        Map.Entry<Double, S> after = this.evaluated.higherEntry(before.getKey());

        return time - before.getKey() <= EPSILON
            || after != null && after.getKey() - before.getKey() <= NEAR + EPSILON && this.moved.applyAsDouble(before.getValue(), after.getValue()) <= JUMP;
    }

    /** Forgets what was worked out for the moments that are not needed to tell the ones from a start to an end. */
    public void keepEvaluated(double start, double end)
    {
        Double first = this.evaluated.floorKey(start);

        if (first != null)
        {
            this.evaluated.headMap(first, false).clear();
        }

        this.evaluated.tailMap(end + EPSILON, false).clear();
        this.known.clear();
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
        Question question = new Question(time, held, evaluated);
        S known = this.known.get(question);

        if (known != null)
        {
            return known;
        }

        IStateBlend<S> blend = held ? (a, b, t) -> t < 0.5D ? a : b : this.blend;
        S state = evaluated ? this.evaluated(time, blend) : this.drawn.sampleOrLatest(time, blend, LATE);

        if (state != null)
        {
            if (this.known.size() >= MAX_KNOWN)
            {
                this.known.clear();
            }

            this.known.put(question, state);
        }

        return state;
    }

    private S evaluated(double time, IStateBlend<S> blend)
    {
        Map.Entry<Double, S> before = this.evaluated.floorEntry(time + EPSILON);
        Map.Entry<Double, S> after = this.evaluated.ceilingEntry(time - EPSILON);

        if (before == null || after == null)
        {
            return null;
        }

        double gap = after.getKey() - before.getKey();

        return gap <= EPSILON ? before.getValue() : blend.blend(before.getValue(), after.getValue(), (time - before.getKey()) / gap);
    }

    /** The present, or the last moment that is known before it while it was not drawn yet; {@code null} for none. */
    public S latest(double now, boolean evaluated)
    {
        if (evaluated)
        {
            return this.evaluated.isEmpty() ? null : this.at(Math.min(now, this.evaluated.lastKey()), true, true);
        }

        return this.drawn.isEmpty() ? null : this.at(Math.min(now, this.drawn.lastTime()), true, false);
    }

    public void clearDrawn()
    {
        this.drawn.clear();
        this.known.clear();
        this.before = null;
        this.last = null;
        this.lost = Double.NEGATIVE_INFINITY;
    }

    public void clearEvaluated()
    {
        this.evaluated.clear();
        this.known.clear();
    }

    public boolean isEmpty()
    {
        return this.drawn.isEmpty() && this.evaluated.isEmpty();
    }
}
