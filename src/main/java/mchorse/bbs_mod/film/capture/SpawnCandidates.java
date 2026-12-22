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
        void capture(int entityId);
    }

    private final Set<Integer> waiting = new LinkedHashSet<>();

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
                sink.capture(entityId);
            }
        }
    }

    public void clear()
    {
        this.waiting.clear();
    }
}
