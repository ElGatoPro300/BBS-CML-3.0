package mchorse.bbs_mod.modifiers.trail;

import java.util.function.IntFunction;

/**
 * Warm-up of the history before a playback that starts in the middle of a film
 * (a video export from tick N): the film is stepped through the ticks that the
 * longest copy can reach back to, in order, so the first exported frame already
 * has its past (with real IK and physics). Zero-UI; the host supplies the
 * stepping.
 */
public final class TrailPreRoll
{
    private TrailPreRoll()
    {
    }

    /**
     * First tick to step from: {@code startTick - window}, never before the
     * first tick the form exists. Equal to {@code startTick} when no warm-up is needed.
     */
    public static int firstTick(int startTick, double window, int formFirstTick)
    {
        return Math.min(startTick, Math.max(formFirstTick, startTick - (int) Math.ceil(Math.max(0D, window))));
    }

    /**
     * Steps {@code [from, startTick)} in order, recording every state.
     *
     * @param step evaluates the film at a tick and returns the form's final state
     * @return how many ticks were stepped
     */
    public static <S> int run(TrailHistory<S> history, int startTick, double window, int formFirstTick, IntFunction<S> step)
    {
        int from = firstTick(startTick, window, formFirstTick);

        history.ensureWindow((int) Math.ceil(window));

        for (int tick = from; tick < startTick; tick++)
        {
            history.record(tick, step.apply(tick));
        }

        return startTick - from;
    }
}
