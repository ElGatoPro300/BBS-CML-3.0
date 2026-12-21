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
    /** How many emitters that ended before an emitter started are listed for it, the nearest in time first. */
    private static final int PREVIOUS = 3;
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
     * @param predicted   blocks between where the previous emitter would be at the start of the next one, going on at its last step, and where the next one is
     */
    public record Link(String kindKey, PacketEmitterMerger.Emitter previous, PacketEmitterMerger.Emitter next, int gap, double[] delta, double[] decimals,
        double predicted)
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
            List<PacketEmitterMerger.Emitter> before = new ArrayList<>();

            for (PacketEmitterMerger.Emitter candidate : sorted)
            {
                int gap = next.start() - candidate.last();

                if (candidate != next && candidate.event().kindKey().equals(next.event().kindKey()) && gap >= -1 && gap <= WINDOW)
                {
                    before.add(candidate);
                }
            }

            before.sort(Comparator.comparingInt((PacketEmitterMerger.Emitter candidate) -> Math.abs(next.start() - candidate.last() - 1)));

            for (int i = 0; i < Math.min(PREVIOUS, before.size()); i++)
            {
                links.add(link(before.get(i), next));
            }
        }

        return links;
    }

    /** @return the lines for the log: the emitters, each cut with its open paths, then each link with the verdict of the join, capped */
    public static List<String> lines(List<PacketEmitterMerger.Cut> cuts, List<Link> links, List<PacketEmitterMerger.Emitter> emitters)
    {
        List<String> lines = new ArrayList<>();

        for (int i = 0; i < emitters.size(); i++)
        {
            lines.add("emitter " + i + " " + name(emitters.get(i).event().kindKey()) + " " + shape(emitters.get(i)) + " " + places(emitters.get(i)));
        }

        for (PacketEmitterMerger.Cut cut : cuts)
        {
            StringBuilder paths = new StringBuilder();

            for (PacketEmitterMerger.Candidate path : cut.candidates())
            {
                paths.append(String.format(" [last=%d gap=%d every=%d packets=%d copies=%d distance=%.3f limit=%.2f %s]", path.last(), path.gap(),
                    path.interval(), path.occurrences(), path.copies(), path.distance(), path.limit(), path.verdict()));
            }

            lines.add(String.format("cut tick=%d %s reason=%s sources=%d copies=%d paths=%d%s %s", cut.tick(), name(cut.kindKey()), cut.reason(),
                cut.sources(), cut.copies(), cut.candidates().size(), paths, cut.detail()).trim());
        }

        for (Link link : links)
        {
            lines.add(String.format("link %s end=%d start=%d gap=%d distance=%.3f predicted=%.3f delta=(%.3f %.3f %.3f) decimals=(%.3f %.3f %.3f) prev[%s] next[%s] -> %s",
                name(link.kindKey()), link.previous().last(), link.next().start(), link.gap(), link.distance(), link.predicted(), link.delta()[0],
                link.delta()[1], link.delta()[2], link.decimals()[0], link.decimals()[1], link.decimals()[2], shape(link.previous()), shape(link.next()),
                EmitterJoin.verdict(link.previous(), link.next(), emitters)));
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

        return new Link(next.event().kindKey(), previous, next, next.start() - previous.last(), delta, decimals, predicted(previous, to, next.start() - previous.last()));
    }

    /** @return how far the first place of the next emitter is from where the previous one would be if it went on at its last step */
    private static double predicted(PacketEmitterMerger.Emitter previous, double[] to, int gap)
    {
        if (!previous.moving() || previous.path().size() < 2 || previous.frequency() < 1)
        {
            double[] still = previous.moving() ? previous.path().get(previous.path().size() - 1) : place(previous);

            return Math.sqrt(Math.pow(to[0] - still[0], 2) + Math.pow(to[1] - still[1], 2) + Math.pow(to[2] - still[2], 2));
        }

        List<double[]> path = previous.path();
        double[] last = path.get(path.size() - 1);
        double[] before = path.get(path.size() - 2);
        double steps = (double) gap / previous.frequency();
        double dx = to[0] - (last[0] + (last[0] - before[0]) * steps);
        double dy = to[1] - (last[1] + (last[1] - before[1]) * steps);
        double dz = to[2] - (last[2] + (last[2] - before[2]) * steps);

        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** @return the first and last place of an emitter, to find it in the take */
    private static String places(PacketEmitterMerger.Emitter emitter)
    {
        double[] first = emitter.moving() ? emitter.path().get(0) : place(emitter);
        double[] last = emitter.moving() ? emitter.path().get(emitter.path().size() - 1) : place(emitter);

        return String.format("from=(%.2f %.2f %.2f) to=(%.2f %.2f %.2f)", first[0], first[1], first[2], last[0], last[1], last[2]);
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
