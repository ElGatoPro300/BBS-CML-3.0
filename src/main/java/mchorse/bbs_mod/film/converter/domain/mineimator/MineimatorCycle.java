package mchorse.bbs_mod.film.converter.domain.mineimator;

/**
 * Keyframes that are repeated between two moments, as Mine-imator does with a walk.
 *
 * @param start where the first repetition begins, in ticks
 * @param end where the last one is cut
 * @param length how long each one is
 */
public record MineimatorCycle(float start, float end, float length)
{
    /** What is left without keyframes before the end, for the movement to stop (a fifth of a second). */
    private static final float STOP = 4F;
    /** What is left after the beginning, whose pose is the one that was there. */
    private static final float BEGIN = 1F;

    public MineimatorCycle
    {
        length = Math.max(1F, length);
    }

    public int getCount()
    {
        return Math.max(0, (int) Math.ceil((this.end - this.start) / this.length));
    }

    /** @return where a keyframe of the file goes in a repetition, or -1 when it is not there */
    public float place(int repetition, float tick)
    {
        float placed = Math.max(this.start + BEGIN, this.start + repetition * this.length + tick);

        return placed > this.end - Math.min(STOP, (this.end - this.start) / 4F) ? -1F : placed;
    }
}
