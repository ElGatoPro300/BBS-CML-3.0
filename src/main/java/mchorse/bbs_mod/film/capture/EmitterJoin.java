package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.List;

/**
 * Joins the emitters of one trail that the capture cut in two (PS17, PS18): a looped command on something that moves, whose emitter ended
 * and another of the same packet began a few ticks later (a gap of lag, a packet that came off the rhythm). It runs once over the finished
 * emitters of a take, and is strict: when in doubt, nothing is joined.
 *
 * <p>Two emitters are a candidate pair when the packet is the same, the second starts on the rhythm of the first (give or take a tick, with
 * at most {@link #MAX_FILL} packets missing between them) and the places are as near as the trail was moving. Then, <em>no other emitter of
 * that particle may have been alive in between</em>, so a tornado or two separate clouds are never joined, with two exceptions. A one-shot
 * emitter of the same packet that sits in the hole, on the rhythm and near the line, is a packet of the trail that the capture left alone
 * (a <em>filler</em>): it takes the place of the packet drawn there, so no particle is lost. And when other emitters are alive, the pair is
 * joined only when it is clearly the best match for both sides, the others are clearly farther, and the decimals of the two places
 * coincide. The places of the packets that never came are drawn between the two. Pure Java.</p>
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
    /** With other emitters alive, the second best match or the nearest other emitter has to be this many times farther. */
    private static final double AMBIGUITY = 1.5D;
    /** The least distance the others are compared with, so a relay with no move at all does not need them at infinity. */
    private static final double MIN_DISTANCE = 0.1D;
    /** How far apart the decimals of the two places may be on each axis, in blocks (0 the same, 0.5 the most apart) [not measured]. */
    private static final double DECIMAL_TOLERANCE = 0.05D;

    /**
     * @param emitters the emitters of the take, the joined ones in the place of the first of each pair
     * @param lines    one line for the log for each join
     */
    public record Result(List<PacketEmitterMerger.Emitter> emitters, List<String> lines)
    {}

    /**
     * What a join is made of.
     *
     * @param steps   the packets of the rhythm from the last of the first to the first of the second
     * @param fillers for each of the {@code steps - 1} missing packets, the one-shot emitter that was there, or {@code null}
     * @param others  how many other emitters of the particle were alive, and the join was confirmed anyway
     */
    private record Plan(int steps, PacketEmitterMerger.Emitter[] fillers, int others)
    {
        private int filled()
        {
            int count = 0;

            for (PacketEmitterMerger.Emitter filler : this.fillers)
            {
                count += filler == null ? 0 : 1;
            }

            return count;
        }
    }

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
                    Plan plan = i == j ? null : plan(first, second, current);

                    if (plan == null)
                    {
                        continue;
                    }

                    lines.add(String.format("join %s [%d..%d] + [%d..%d] missing=%d fromOneShots=%d aliveOthers=%d distance=%.3f",
                        first.event().kindKey().replace('\u0000', ' ').trim(), first.start(), first.last(), second.start(), second.last(),
                        plan.steps() - 1, plan.filled(), plan.others(), distance(first, second)));
                    current.set(i, merged(first, second, plan));
                    removeSame(current, second);

                    for (PacketEmitterMerger.Emitter filler : plan.fillers())
                    {
                        removeSame(current, filler);
                    }

                    again = true;

                    break;
                }
            }
        }

        return new Result(current, lines);
    }

    /** @return how a pair is joined, or {@code null} when it is not one trail */
    private static Plan plan(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, List<PacketEmitterMerger.Emitter> all)
    {
        int steps = steps(first, second);

        if (steps < 0)
        {
            return null;
        }

        PacketEmitterMerger.Emitter[] fillers = fillers(first, second, steps, all);
        List<PacketEmitterMerger.Emitter> others = alive(first, second, fillers, all);

        return others.isEmpty() || confirmReason(first, second, others, all) == null ? new Plan(steps, fillers, others.size()) : null;
    }

    /** @return the other emitters of the particle that were alive while the two were, not counting the one-shots that fill the hole */
    private static List<PacketEmitterMerger.Emitter> alive(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second,
        PacketEmitterMerger.Emitter[] fillers, List<PacketEmitterMerger.Emitter> all)
    {
        List<PacketEmitterMerger.Emitter> others = new ArrayList<>();

        for (PacketEmitterMerger.Emitter other : all)
        {
            if (other != first && other != second && !contains(fillers, other) && other.event().kindKey().equals(first.event().kindKey())
                && other.last() >= first.start() && other.start() <= second.last())
            {
                others.add(other);
            }
        }

        return others;
    }

    /**
     * Says, for the log, whether two emitters would be joined and, when not, which rule stops it. It changes nothing.
     *
     * @return {@code joinable}, or the first rule that fails
     */
    public static String verdict(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, List<PacketEmitterMerger.Emitter> all)
    {
        int gap = second.start() - first.last();

        if (first.occurrences() < 2)
        {
            return "the first has one packet";
        }

        if (gap < 1)
        {
            return "they overlap in time";
        }

        if (first.copies() != second.copies() || !first.event().withoutPlace().equals(second.event().withoutPlace()))
        {
            return "the packet differs";
        }

        if (second.occurrences() >= 2 && second.frequency() != first.frequency())
        {
            return "the rhythm differs (" + first.frequency() + " and " + second.frequency() + ")";
        }

        int steps = Math.max(1, (int) Math.round((double) gap / first.frequency()));

        if (steps - 1 > MAX_FILL)
        {
            return "the gap is too long (" + (steps - 1) + " missing)";
        }

        if (Math.abs(gap - steps * first.frequency()) > JITTER)
        {
            return "the start is off the rhythm";
        }

        double limit = Math.min(STEP_LIMIT, steps * Math.max(MIN_STEP, STEP_FACTOR * meanStep(first)));

        if (distance(first, second) > limit)
        {
            return String.format("too far (%.2f blocks, the limit is %.2f)", distance(first, second), limit);
        }

        List<PacketEmitterMerger.Emitter> others = alive(first, second, fillers(first, second, steps, all), all);
        String reason = others.isEmpty() ? null : confirmReason(first, second, others, all);

        return reason == null ? "joinable" : "not confirmed, " + others.size() + " others alive: " + reason;
    }

    /** @return the packets of the rhythm between the last of the first and the first of the second when they may be one trail, or -1 */
    private static int steps(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second)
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

        return distance(first, second) <= Math.min(STEP_LIMIT, steps * Math.max(MIN_STEP, STEP_FACTOR * meanStep(first))) ? steps : -1;
    }

    /**
     * The one-shot emitters of the same packet that sit in the hole: each on a slot of the rhythm (give or take a tick), near the line
     * between the two, and no two on one slot. A slot with none is {@code null}, and its packet is drawn.
     */
    private static PacketEmitterMerger.Emitter[] fillers(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, int steps,
        List<PacketEmitterMerger.Emitter> all)
    {
        PacketEmitterMerger.Emitter[] fillers = new PacketEmitterMerger.Emitter[Math.max(0, steps - 1)];
        double[] from = last(first);
        double[] to = first(second);
        double near = Math.max(MIN_STEP, STEP_FACTOR * meanStep(first));

        for (PacketEmitterMerger.Emitter shot : all)
        {
            if (shot == first || shot == second || shot.occurrences() != 1 || shot.copies() != first.copies()
                || !shot.event().withoutPlace().equals(first.event().withoutPlace()))
            {
                continue;
            }

            for (int slot = 1; slot < steps; slot++)
            {
                double t = (double) slot / steps;
                double[] line = {from[0] + (to[0] - from[0]) * t, from[1] + (to[1] - from[1]) * t, from[2] + (to[2] - from[2]) * t};

                if (fillers[slot - 1] == null && Math.abs(shot.start() - (first.last() + slot * first.frequency())) <= JITTER && shot.event().distanceTo(line) <= near)
                {
                    fillers[slot - 1] = shot;

                    break;
                }
            }
        }

        return fillers;
    }

    /**
     * With other emitters of the particle alive, the join needs more than a fit: the pair is the nearest for both sides with the next one
     * clearly farther, the others are clearly farther from the relay than the two are from each other, and the decimals of the two places
     * coincide on every axis.
     */
    private static String confirmReason(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, List<PacketEmitterMerger.Emitter> others,
        List<PacketEmitterMerger.Emitter> all)
    {
        double apart = Math.max(MIN_DISTANCE, distance(first, second));
        double[] from = last(first);
        double[] to = first(second);

        for (int axis = 0; axis < 3; axis++)
        {
            double difference = Math.abs((from[axis] - Math.floor(from[axis])) - (to[axis] - Math.floor(to[axis])));

            if (Math.min(difference, 1D - difference) > DECIMAL_TOLERANCE)
            {
                return String.format("the decimals differ by %.3f on axis %d", Math.min(difference, 1D - difference), axis);
            }
        }

        for (PacketEmitterMerger.Emitter other : others)
        {
            double[] place = placeAt(other, first.last());
            double dx = place[0] - from[0];
            double dy = place[1] - from[1];
            double dz = place[2] - from[2];
            double near = Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (near < AMBIGUITY * apart)
            {
                return String.format("another emitter is %.2f blocks from the relay (the pair is %.2f apart)", near, apart);
            }
        }

        double nearestNext = Double.POSITIVE_INFINITY;
        double nearestPrevious = Double.POSITIVE_INFINITY;

        for (PacketEmitterMerger.Emitter other : all)
        {
            if (other != second && steps(first, other) >= 0)
            {
                nearestNext = Math.min(nearestNext, Math.max(MIN_DISTANCE, distance(first, other)));
            }

            if (other != first && other.occurrences() >= 2 && steps(other, second) >= 0)
            {
                nearestPrevious = Math.min(nearestPrevious, Math.max(MIN_DISTANCE, distance(other, second)));
            }
        }

        if (nearestNext < AMBIGUITY * apart)
        {
            return String.format("another emitter could follow the first, %.2f blocks away", nearestNext);
        }

        return nearestPrevious < AMBIGUITY * apart ? String.format("another emitter could precede the second, %.2f blocks away", nearestPrevious) : null;
    }

    private static PacketEmitterMerger.Emitter merged(PacketEmitterMerger.Emitter first, PacketEmitterMerger.Emitter second, Plan plan)
    {
        List<double[]> places = new ArrayList<>(places(first));
        double[] from = last(first);
        double[] to = first(second);

        for (int slot = 1; slot < plan.steps(); slot++)
        {
            PacketEmitterMerger.Emitter filler = plan.fillers()[slot - 1];
            double t = (double) slot / plan.steps();

            places.add(filler != null ? new double[] {filler.event().x(), filler.event().y(), filler.event().z()}
                : new double[] {from[0] + (to[0] - from[0]) * t, from[1] + (to[1] - from[1]) * t, from[2] + (to[2] - from[2]) * t});
        }

        places.addAll(places(second));

        boolean moved = false;

        for (double[] place : places)
        {
            moved |= place[0] != places.get(0)[0] || place[1] != places.get(0)[1] || place[2] != places.get(0)[2];
        }

        return new PacketEmitterMerger.Emitter(first.event(), first.copies(), first.start(), first.frequency(), places.size(), moved ? places : null);
    }

    private static boolean contains(PacketEmitterMerger.Emitter[] emitters, PacketEmitterMerger.Emitter emitter)
    {
        for (PacketEmitterMerger.Emitter candidate : emitters)
        {
            if (candidate == emitter)
            {
                return true;
            }
        }

        return false;
    }

    /** Takes an emitter out of a list by identity: two emitters of equal values are not the same one. */
    private static void removeSame(List<PacketEmitterMerger.Emitter> emitters, PacketEmitterMerger.Emitter emitter)
    {
        for (int i = 0; emitter != null && i < emitters.size(); i++)
        {
            if (emitters.get(i) == emitter)
            {
                emitters.remove(i);

                return;
            }
        }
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

    /** @return where an emitter is at a tick: the place of the packet nearest to it, the first or the last one outside its run */
    private static double[] placeAt(PacketEmitterMerger.Emitter emitter, int tick)
    {
        List<double[]> places = places(emitter);
        int index = emitter.frequency() > 0 ? (int) Math.round((double) (tick - emitter.start()) / emitter.frequency()) : 0;

        return places.get(Math.max(0, Math.min(places.size() - 1, index)));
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
