package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Describes, for the log, how the emitters of a take follow one another (PS16): for each emitter, the emitter of the same particle that
 * ended just before it started, and how far apart they are in ticks, in blocks and in the decimals of their places. It is what a join
 * pass (a trail that the capture cut in two) would have to decide on, measured first. It changes nothing. Pure Java.
 */
public final class EmitterJoinReport
{
    /** The ticks before an emitter starts in which another one that ended is taken as the one before it. */
    private static final int WINDOW = 8;
    /** The most lines a report writes, so a big take does not fill the log. */
    private static final int MAX_LINES = 400;

    /**
     * Two emitters of one particle that follow each other.
     *
     * @param kindKey     the particle with its arguments
     * @param previous    the emitter that ended
     * @param next        the emitter that started after it
     * @param gap         ticks from the last packet of the previous one to the first of the next (1 is a relay with no hole)
     * @param delta       blocks the place moved on each axis between the two packets
     * @param decimals    how far apart the decimals of the two places are on each axis, from 0 (the same) to 0.5
     */
    public record Link(String kindKey, PacketEmitterMerger.Emitter previous, PacketEmitterMerger.Emitter next, int gap, double[] delta, double[] decimals)
    {
        /** @return blocks between the last place of the previous emitter and the first of the next one */
        public double distance()
        {
            return Math.sqrt(this.delta[0] * this.delta[0] + this.delta[1] * this.delta[1] + this.delta[2] * this.delta[2]);
        }
    }

    private EmitterJoinReport()
    {}

    /** @return the links of the emitters, in the order the next emitters start */
    public static List<Link> links(List<PacketEmitterMerger.Emitter> emitters)
    {
        List<PacketEmitterMerger.Emitter> sorted = new ArrayList<>(emitters);
        List<Link> links = new ArrayList<>();

        sorted.sort(Comparator.comparingInt(PacketEmitterMerger.Emitter::start));

        for (PacketEmitterMerger.Emitter next : sorted)
        {
            PacketEmitterMerger.Emitter best = null;

            for (PacketEmitterMerger.Emitter candidate : sorted)
            {
                int gap = next.start() - candidate.last();

                if (candidate == next || !candidate.event().kindKey().equals(next.event().kindKey()) || gap < -1 || gap > WINDOW)
                {
                    continue;
                }

                if (best == null || Math.abs(next.start() - candidate.last() - 1) < Math.abs(next.start() - best.last() - 1))
                {
                    best = candidate;
                }
            }

            if (best != null)
            {
                links.add(link(best, next));
            }
        }

        return links;
    }

    /** @return the lines for the log: each cut with its reason, then each link, capped */
    public static List<String> lines(List<PacketEmitterMerger.Cut> cuts, List<Link> links)
    {
        List<String> lines = new ArrayList<>();

        for (PacketEmitterMerger.Cut cut : cuts)
        {
            lines.add(String.format("cut tick=%d %s reason=%s prevEnd=%d gap=%d interval=%d prevPackets=%d distance=%.3f sources=%d %s",
                cut.tick(), name(cut.kindKey()), cut.reason(), cut.previousEnd(), cut.gap(), cut.interval(), cut.occurrences(), cut.distance(),
                cut.sources(), cut.detail()).trim());
        }

        for (Link link : links)
        {
            lines.add(String.format("link %s end=%d start=%d gap=%d distance=%.3f delta=(%.3f %.3f %.3f) decimals=(%.3f %.3f %.3f) prev[%s] next[%s]",
                name(link.kindKey()), link.previous().last(), link.next().start(), link.gap(), link.distance(), link.delta()[0], link.delta()[1],
                link.delta()[2], link.decimals()[0], link.decimals()[1], link.decimals()[2], shape(link.previous()), shape(link.next())));
        }

        return lines.size() > MAX_LINES ? new ArrayList<>(lines.subList(0, MAX_LINES)) : lines;
    }

    private static Link link(PacketEmitterMerger.Emitter previous, PacketEmitterMerger.Emitter next)
    {
        double[] from = previous.moving() ? previous.path().get(previous.path().size() - 1) : place(previous);
        double[] to = next.moving() ? next.path().get(0) : place(next);
        double[] delta = new double[3];
        double[] decimals = new double[3];

        for (int i = 0; i < 3; i++)
        {
            double difference = Math.abs((from[i] - Math.floor(from[i])) - (to[i] - Math.floor(to[i])));

            delta[i] = to[i] - from[i];
            decimals[i] = Math.min(difference, 1D - difference);
        }

        return new Link(next.event().kindKey(), previous, next, next.start() - previous.last(), delta, decimals);
    }

    private static double[] place(PacketEmitterMerger.Emitter emitter)
    {
        return new double[] {emitter.event().x(), emitter.event().y(), emitter.event().z()};
    }

    /** @return start, last, rhythm, packets and whether it moved, in a few words */
    private static String shape(PacketEmitterMerger.Emitter emitter)
    {
        return "start=" + emitter.start() + " last=" + emitter.last() + " every=" + emitter.frequency() + " packets=" + emitter.occurrences()
            + " copies=" + emitter.copies() + (emitter.moving() ? " moving" : " still");
    }

    private static String name(String kindKey)
    {
        return kindKey.replace('\u0000', ' ').trim();
    }
}
