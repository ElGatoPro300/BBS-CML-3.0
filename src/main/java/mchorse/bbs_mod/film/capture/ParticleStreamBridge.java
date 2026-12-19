package mchorse.bbs_mod.film.capture;

import java.util.List;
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

    /**
     * @param accepts whether a particle type plays
     * @param shift   the ticks the stream is moved by; the emitters keep the ticks it plays at
     * @param from    the first tick of the stream that plays
     * @param to      the last tick of the stream that plays, 0 for no end
     * @param limit   the most emitters a group may hold
     */
    public static Plan plan(ParticleStream stream, Predicate<String> accepts, int shift, int from, int to, int limit)
    {
        PacketEmitterMerger merger = new PacketEmitterMerger(limit);
        int packets = 0;

        for (int i = 0; i < stream.size(); i++)
        {
            ParticleStream.Event event = stream.get(i);
            ParticleStream.Kind kind = stream.kinds().get(event.kind());
            int tick = event.tick() + shift;

            if (event.tick() < from || to > 0 && event.tick() > to || tick < 0 || !accepts.test(kind.particle()))
            {
                continue;
            }

            packets += 1;
            merger.add(tick, new PacketParticleEvent(kind.particle(), kind.arguments(), event.x(), event.y(), event.z(),
                event.offsetX(), event.offsetY(), event.offsetZ(), event.speed(), event.count()));
        }

        List<PacketEmitterMerger.Emitter> emitters = merger.finish();

        return new Plan(emitters, packets, merger.getRefused());
    }
}
