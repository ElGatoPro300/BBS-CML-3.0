package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Moves events from one stream into another: the kinds are joined, the ticks and places are moved by what the two streams differ in, and
 * the events whose tick would be before 0 stay where they are. Pure Java.
 */
public final class ParticleStreamMerge
{
    /**
     * @param merged the target with the events that moved
     * @param rest   the source, without the events that moved when they were taken out, whole otherwise
     * @param moved  how many events moved
     * @param stayed how many of the chosen events stayed, because their tick would be before 0
     * @param taken  which events of the source moved
     */
    public record Result(ParticleStream merged, ParticleStream rest, int moved, int stayed, boolean[] taken)
    {}

    private ParticleStreamMerge()
    {}

    /**
     * @param chosen    which events of the source take part
     * @param tickDelta added to the tick of each event
     * @param remove    whether the events that moved leave the source
     */
    public static Result transfer(ParticleStream source, IntPredicate chosen, ParticleStream target, int tickDelta, float dx, float dy, float dz, boolean remove)
    {
        List<ParticleStream.Kind> kinds = new ArrayList<>(target.kinds());
        List<ParticleStream.Event> events = new ArrayList<>();
        boolean[] taken = new boolean[source.size()];
        int moved = 0;
        int stayed = 0;

        for (int i = 0; i < target.size(); i++)
        {
            events.add(target.get(i));
        }

        for (int i = 0; i < source.size(); i++)
        {
            ParticleStream.Event event = source.get(i);

            if (!chosen.test(i))
            {
                continue;
            }

            if (event.tick() + tickDelta < 0)
            {
                stayed += 1;

                continue;
            }

            ParticleStream.Kind kind = source.kinds().get(event.kind());
            int index = kinds.indexOf(kind);

            if (index < 0)
            {
                index = kinds.size();
                kinds.add(kind);
            }

            events.add(new ParticleStream.Event(event.tick() + tickDelta, index, event.x() + dx, event.y() + dy, event.z() + dz,
                event.offsetX(), event.offsetY(), event.offsetZ(), event.speed(), event.count()));
            taken[i] = true;
            moved += 1;
        }

        return new Result(ParticleStream.of(kinds, events), remove ? source.without((index) -> taken[index]) : source, moved, stayed, taken);
    }
}
