package mchorse.bbs_mod.modifiers.trail;

/**
 * Per-form state of a Trail on a live entity (a morphed player, a selector
 * entity): the recorded poses by game tick and when the history began. Owned by
 * the form's renderer, so it lives and dies with the form instance.
 */
public final class TrailLiveState
{
    /** Position and body yaw of the entity at one game tick: x, y, z, yaw (degrees). */
    public static final IStateBlend<double[]> BLEND = (a, b, t) ->
    {
        double diff = ((b[3] - a[3]) % 360D + 540D) % 360D - 180D;

        return new double[] {
            a[0] + (b[0] - a[0]) * t,
            a[1] + (b[1] - a[1]) * t,
            a[2] + (b[2] - a[2]) * t,
            a[3] + diff * t
        };
    };

    private final TrailHistory<double[]> history = new TrailHistory<>(0);
    private int lastAge = Integer.MIN_VALUE;
    private int firstAge;
    private TrailAxisTable path;
    private int pathStart;
    private int lastPathAge;
    private double[] lastPoint;

    public TrailHistory<double[]> history()
    {
        return this.history;
    }

    /** First game tick of the current continuous history: copies reaching before it stay hidden. */
    public int firstAge()
    {
        return this.firstAge;
    }

    /**
     * Records the entity's pose of game tick {@code age}; a gap (teleport,
     * pause, reload) restarts the history so copies do not reach across it.
     */
    public void record(int age, double x, double y, double z, double yaw, int window)
    {
        this.history.ensureWindow(window);

        if (this.history.isEmpty() || (age != this.lastAge && age != this.lastAge + 1))
        {
            this.firstAge = age;
        }

        this.history.record(age, new double[] {x, y, z, yaw});
        this.lastAge = age;
    }

    /**
     * Adds the entity's position of game tick {@code age} to the path length
     * (call after {@link #record}); a step longer than {@code breakDistance} is a cut.
     */
    public void recordPath(int age, double x, double y, double z, double breakDistance)
    {
        if (this.path == null || this.pathStart != this.firstAge)
        {
            this.path = new TrailAxisTable(this.firstAge, 1D);
            this.pathStart = this.firstAge;
            this.lastPathAge = age;
            this.lastPoint = new double[] {x, y, z};

            return;
        }

        if (age == this.lastPathAge + 1)
        {
            this.path.append(TrailPath.increment(x - this.lastPoint[0], y - this.lastPoint[1], z - this.lastPoint[2], breakDistance));
            this.lastPathAge = age;
            this.lastPoint = new double[] {x, y, z};
        }
    }

    /** Path length by game tick, or {@code null} before the first record. */
    public TrailAxis pathAxis()
    {
        return this.path;
    }

    /** Forgets everything (the form lost its Trail). */
    public void reset()
    {
        this.history.clear();
        this.lastAge = Integer.MIN_VALUE;
        this.path = null;
    }
}
