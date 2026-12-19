package mchorse.bbs_mod.film.capture;

import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * Turns the part of a Particle stream that plays (its types, its range of ticks, its shift) into the emitters of a Particle group, so a
 * heavy effect can be edited in detail. The packets are merged as the capture merges them, under the same limit of emitters, and what
 * does not fit is counted so the author is told. Pure Java.
 */
public final class ParticleStreamBridge
{
    /** From this many emitters on the author is asked before the group is made: it is a lot to edit. */
    public static final int SOFT_LIMIT = 256;

    /**
     * What a conversion makes.
     *
     * @param packets the packets that were selected
     * @param refused how many of them did not fit in the emitters a group may hold
     */
    public record Plan(List<PacketEmitterMerger.Emitter> emitters, int packets, int refused)
    {
        /** Whether the author is to be asked first. */
        public boolean big()
        {
            return EmitterPool.count(this.emitters) > SOFT_LIMIT;
        }
    }

    private ParticleStreamBridge()
    {}

    /** @return whether the event at a position plays, by its type and the range of ticks of the stream (its own ticks, before the shift) */
    public static boolean plays(ParticleStream stream, int index, Predicate<String> accepts, int from, int to)
    {
        ParticleStream.Event event = stream.get(index);

        return event.tick() >= from && (to <= 0 || event.tick() <= to) && accepts.test(stream.kinds().get(event.kind()).particle());
    }

    /** @return the event at a position as the packet it was */
    public static PacketParticleEvent packet(ParticleStream stream, int index)
    {
        ParticleStream.Event event = stream.get(index);
        ParticleStream.Kind kind = stream.kinds().get(event.kind());

        return new PacketParticleEvent(kind.particle(), kind.arguments(), event.x(), event.y(), event.z(),
            event.offsetX(), event.offsetY(), event.offsetZ(), event.speed(), event.count());
    }

    /**
     * @param accepts whether a particle type plays
     * @param shift   the ticks the stream is moved by; the emitters keep the ticks it plays at
     * @param from    the first tick of the stream that plays
     * @param to      the last tick of the stream that plays, 0 for no end
     * @param limit   the most emitters a group may hold
     */
    public static Plan plan(ParticleStream stream, Predicate<String> accepts, int shift, int from, int to, int limit)
    {
        return plan(stream, accepts, shift, from, to, limit, (index) -> true);
    }

    /** The same for the events that {@code chosen} says only, which is how a part of a stream is made into a group. */
    public static Plan plan(ParticleStream stream, Predicate<String> accepts, int shift, int from, int to, int limit, IntPredicate chosen)
    {
        PacketEmitterMerger merger = new PacketEmitterMerger(limit);
        int packets = 0;

        for (int i = 0; i < stream.size(); i++)
        {
            int tick = stream.get(i).tick() + shift;

            if (tick < 0 || !plays(stream, i, accepts, from, to) || !chosen.test(i))
            {
                continue;
            }

            packets += 1;
            merger.add(tick, packet(stream, i));
        }

        List<PacketEmitterMerger.Emitter> emitters = merger.finish();

        return new Plan(emitters, packets, merger.getRefused());
    }
}
