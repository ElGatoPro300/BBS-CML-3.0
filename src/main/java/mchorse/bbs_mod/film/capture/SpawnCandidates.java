package mchorse.bbs_mod.film.capture;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The entities that were born during a take, as the server announced them, until they are captured or refused. One that is born out of
 * the area, or too far to be in the world of the client, waits for as long as the take runs, as it can come later.
 */
public final class SpawnCandidates
{
    /** What the world says of a candidate. */
    public enum Place
    {
        /** Out of the area, or not in the world of the client. */
        AWAY,
        INSIDE,
        /** It is never captured: its type is left out, it is dead or it is in the film already. */
        REFUSED
    }

    /** The world queries the candidates need, given by the adapter. */
    public interface Resolver
    {
        Place find(int entityId);
    }

    /** What happens to a candidate that is inside the area. */
    public interface Sink
    {
        /** @return whether it was captured, so it counts for the limit */
        boolean capture(int entityId);
    }

    private final Set<Integer> waiting = new LinkedHashSet<>();
    private int limit;
    private int captured;
    private int leftOut;
    private boolean warned;

    /** A take starts. {@code limit} is how many are captured at most, 0 for as many as there are. */
    public void begin(int limit)
    {
        this.clear();
        this.limit = limit;
    }

    public int getLimit()
    {
        return this.limit;
    }

    /** How many were inside the area once the limit was reached. */
    public int getLeftOut()
    {
        return this.leftOut;
    }

    /** @return {@code true} once, after the first one is left out */
    public boolean takeWarning()
    {
        boolean warn = this.leftOut > 0 && !this.warned;

        this.warned |= warn;

        return warn;
    }

    public void announce(int entityId)
    {
        this.waiting.add(entityId);
    }

    public boolean isEmpty()
    {
        return this.waiting.isEmpty();
    }

    /** One tick: captures the ones that are inside, in the order they were born, and forgets the refused ones. */
    public void tick(Resolver resolver, Sink sink)
    {
        Iterator<Integer> iterator = this.waiting.iterator();

        while (iterator.hasNext())
        {
            int entityId = iterator.next();
            Place place = resolver.find(entityId);

            if (place != Place.AWAY)
            {
                iterator.remove();
            }

            if (place == Place.INSIDE)
            {
                if (this.limit > 0 && this.captured >= this.limit)
                {
                    this.leftOut += 1;
                }
                else if (sink.capture(entityId))
                {
                    this.captured += 1;
                }
            }
        }
    }

    public void clear()
    {
        this.waiting.clear();
        this.limit = 0;
        this.captured = 0;
        this.leftOut = 0;
        this.warned = false;
    }
}
