package mchorse.bbs_mod.film.replays.runtime;

import java.util.HashSet;
import java.util.Set;

/** Per-session clock history and irreversible event boundaries, independent of Minecraft. */
public final class ActorPlaybackState
{
    private final Set<Integer> appliedEvents = new HashSet<>();
    private int previousTick = Integer.MIN_VALUE;
    private int previousLocalTick = Integer.MIN_VALUE;

    /** Returns true only when this sample continues the preceding frame. */
    public boolean sample(int tick, int localTick)
    {
        boolean continuous = this.previousTick != Integer.MIN_VALUE
            && tick == this.previousTick + 1 && localTick == this.previousLocalTick + 1;

        this.previousTick = tick;
        this.previousLocalTick = localTick;

        return continuous;
    }

    /** Seeking never consumes this boundary; revisiting an executed frame does not repeat it. */
    public boolean applyEvents(int tick)
    {
        return tick >= 0 && this.appliedEvents.add(tick);
    }
}
