package mchorse.bbs_mod.film.capture;

import java.util.HashSet;
import java.util.Set;

/** The same sound reaching the capture twice in a tick for the same entity is recorded once. */
public final class SoundDedup
{
    private final Set<String> seen = new HashSet<>();
    private int tick = Integer.MIN_VALUE;

    public boolean accept(int tick, int entityId, String soundId)
    {
        if (tick != this.tick)
        {
            this.seen.clear();
            this.tick = tick;
        }

        return this.seen.add(entityId + "|" + soundId);
    }

    public void clear()
    {
        this.seen.clear();
        this.tick = Integer.MIN_VALUE;
    }
}
