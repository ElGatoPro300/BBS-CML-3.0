package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.List;

/**
 * Joins the emitters of one trail that the capture cut in two (PS17): a looped command on something that moves, whose emitter ended and
 * another of the same packet began a few ticks later (a gap of lag, a packet that came off the rhythm). It runs once over the finished
 * emitters of a take, and is strict: two emitters are joined only when the packet is the same, the second starts on the rhythm of the
 * first (give or take a tick, with at most {@link #MAX_FILL} packets missing between them), the places are as near as the trail was
 * moving, and <em>no other emitter of that particle was alive in between</em>, so a tornado or two separate clouds are never joined.
 * When in doubt, nothing is joined. The places of the packets that never came are drawn between the two. Pure Java.
 */
public final class EmitterJoin
{
    /** The packets that may be missing between two emitters for them to be one trail: the ticks of lag the pass bridges. */
    public static final int MAX_FILL = 4;
    /** The ticks the start of the second may be off the rhythm of the first. */
    private static final int JITTER = 1;
    /** The least a trail is taken to move in a step, in blocks, so a still trail that moves a little is joined. */
    private static final double MIN_STEP = 0.5D;
    /** How many times its own mean step the trail may move across the gap, for each step. */
    private static final double STEP_FACTOR = 2D;
    /** The most a trail may move across the gap, in blocks. */
    private static final double STEP_LIMIT = 16D;

    /**
     * @param emitters the emitters of the take, the joined ones in the place of the first of each pair
     * @param lines    one line for the log for each join
     */
    public record Result(List<PacketEmitterMerger.Emitter> emitters, List<String> lines)
    {}

    private EmitterJoin()
    {}

    public static Result join(List<PacketEmitterMerger.Emitter> emitters)
    {
        List<PacketEmitterMerger.Emitter> current = new ArrayList<>(emitters);
        List<String> lines = new ArrayList<>();
        boolean again = true;

        while (again)
        {
            again = false;

            for (int i = 0; i < current.size() && !again; i++)
            {
                PacketEmitterMerger.Emitter first = current.get(i);

                if (first.occurrences() < 2)
                {
                    continue;
                }

                for (int j = 0; j < current.size(); j++)
                {
                    PacketEmitterMerger.Emitter second = current.get(j);
                    int missing = i == j ? -1 : missing(first, second, current);

                    if (missing < 0)
                    {
                        continue;
                    }

                    lines.add(String.format("join %s [%d..%d] + [%d..%d] missing=%d distance=%.3f", first.event().kindKey().replace('\u0000', ' ').trim(),
                        first.start(), first.last(), second.start(), second.last(), missing, distance(first, second)));
                    current.set(i, merged(first, second, missing));
                    current.remove(j);

                    again = true;

                    break;
                }
            }
        }

        return new Result(current, lines);
    }

    /** @return how many packets are missing between the two when they are one trail, or -1 when they are not */
    private static int missing(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, List<PacketEmitterMerger.Emitter> all)
    {
        int gap = second.start() - first.last();
        int interval = first.frequency();

        if (gap < 1 || first.copies() != second.copies() || !first.event().withoutPlace().equals(second.event().withoutPlace()))
        {
            return -1;
        }

        if (second.occurrences() >= 2 && second.frequency() != interval)
        {
            return -1;
        }

        int steps = Math.max(1, (int) Math.round((double) gap / interval));

        if (steps - 1 > MAX_FILL || Math.abs(gap - steps * interval) > JITTER)
        {
            return -1;
        }

        if (distance(first, second) > Math.min(STEP_LIMIT, steps * Math.max(MIN_STEP, STEP_FACTOR * meanStep(first))) || crowded(first, second, all))
        {
            return -1;
        }

        return steps - 1;
    }

    /** @return whether another emitter of the same particle was alive while the two were, which makes it unclear that they are one trail */
    private static boolean crowded(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, List<PacketEmitterMerger.Emitter> all)
    {
        String kind = first.event().kindKey();

        for (PacketEmitterMerger.Emitter other : all)
        {
            if (other != first && other != second && other.event().kindKey().equals(kind) && other.last() >= first.start() && other.start() <= second.last())
            {
                return true;
            }
        }

        return false;
    }

    private static PacketEmitterMerger.Emitter merged(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, int missing)
    {
        List<double[]> places = new ArrayList<>(places(first));
        double[] from = last(first);
        double[] to = first(second);

        for (int i = 1; i <= missing; i++)
        {
            double t = (double) i / (missing + 1);

            places.add(new double[] {from[0] + (to[0] - from[0]) * t, from[1] + (to[1] - from[1]) * t, from[2] + (to[2] - from[2]) * t});
        }

        places.addAll(places(second));

        boolean moved = false;

        for (double[] place : places)
        {
            moved |= place[0] != places.get(0)[0] || place[1] != places.get(0)[1] || place[2] != places.get(0)[2];
        }

        return new PacketEmitterMerger.Emitter(first.event(), first.copies(), first.start(), first.frequency(), places.size(), moved ? places : null);
    }

    /** @return the place of each packet of an emitter, in order */
    private static List<double[]> places(PacketEmitterMerger.Emitter emitter)
    {
        if (emitter.moving())
        {
            return emitter.path();
        }

        List<double[]> places = new ArrayList<>();

        for (int i = 0; i < emitter.occurrences(); i++)
        {
            places.add(new double[] {emitter.event().x(), emitter.event().y(), emitter.event().z()});
        }

        return places;
    }

    private static double[] first(PacketEmitterMerger.Emitter emitter)
    {
        return places(emitter).get(0);
    }

    private static double[] last(PacketEmitterMerger.Emitter emitter)
    {
        List<double[]> places = places(emitter);

        return places.get(places.size() - 1);
    }

    /** @return blocks from the last place of the first emitter to the first place of the second */
    private static double distance(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second)
    {
        double[] from = last(first);
        double[] to = first(second);
        double dx = to[0] - from[0];
        double dy = to[1] - from[1];
        double dz = to[2] - from[2];

        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** @return the blocks an emitter moved between two packets on average, 0 for a still one */
    private static double meanStep(PacketEmitterMerger.Emitter emitter)
    {
        List<double[]> places = places(emitter);
        double length = 0D;

        for (int i = 1; i < places.size(); i++)
        {
            double dx = places.get(i)[0] - places.get(i - 1)[0];
            double dy = places.get(i)[1] - places.get(i - 1)[1];
            double dz = places.get(i)[2] - places.get(i - 1)[2];

            length += Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        return places.size() > 1 ? length / (places.size() - 1) : 0D;
    }
}
