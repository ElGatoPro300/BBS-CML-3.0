package mchorse.bbs_mod.particles.emission;

/**
 * Which ticks have to be made to bring particles to a tick. Particles only move forward, so a film that jumps makes
 * them again from the ticks before, while a preview just goes on one step. Pure Java.
 */
public final class ParticleTimeline
{
    /** The tick of particles that were never brought to one. */
    public static final int NONE = Integer.MIN_VALUE;

    private ParticleTimeline()
    {}

    public enum Mode
    {
        /** A film: the same tick shows the same particles, so a jump makes them again from the ticks before it. */
        REBUILD,
        /** A preview: any change of tick is one step, forward or back, and nothing is made again. */
        FOLLOW
    }

    /**
     * @param reset whether the particles are cleared before the ticks are made
     * @param first the first tick to make
     * @param last  the last tick to make; before {@code first} when there is nothing to make
     */
    public record Plan(boolean reset, int first, int last)
    {
        public boolean isEmpty()
        {
            return this.first > this.last;
        }
    }

    /**
     * @param lastTick the tick the particles are at, {@link #NONE} when they are new
     * @param history  how many ticks before the target are made again after a jump, in {@link Mode#REBUILD}
     */
    public static Plan plan(Mode mode, int lastTick, int target, int history)
    {
        target = Math.max(0, target);

        if (target == lastTick)
        {
            return new Plan(false, 1, 0);
        }

        if (mode == Mode.FOLLOW || lastTick != NONE && target == lastTick + 1)
        {
            return new Plan(false, target, target);
        }

        return new Plan(true, Math.max(0, target - Math.max(0, history)), target);
    }
}
