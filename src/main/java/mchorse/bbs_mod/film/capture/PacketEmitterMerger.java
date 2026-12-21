package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns the particle packets of a take into the emitters of a Particle group, without losing a particle: the particles of a packet are
 * never fewer in the emitters than in the packet, and only what repeats <em>exactly</em> is stored once.
 *
 * <p>Three things are merged, and nothing else. Packets of one tick that are the same in every value are one emitter with the particles
 * of all of them (the same draws, added). The same packet at ticks that are all the same distance apart, give or take a tick of jitter
 * (a packet is stamped with the tick the client was at when it arrived), is one continuous emitter that starts at the first and goes on
 * while they come (a looped command); its ticks are put back on its own rhythm, and the particles are the same. The same packet that only changes its place, one at a time, a short
 * way each time, is the same emitter with a path of places (a looped command on something that moves). Several sources of one kind in a
 * tick (the points of a tornado) are followed as one path each, a packet going to the nearest path that fits only when that is clear, and
 * a link among several sources is taken for a path only after {@link #CONFIRM} packets; the rest are one-shots, which {@link EmitterPool}
 * deals to slots. A packet at another distance, with another count or with anything different, starts an emitter of its own; when in
 * doubt, it is not merged. Pure Java.</p>
 */
public final class PacketEmitterMerger
{
    /** How many emitters a take keeps by default: a new one past it is refused and counted. */
    public static final int DEFAULT_LIMIT = 1024;

    /**
     * One emitter of the take.
     *
     * @param copies      the identical packets that came in each tick
     * @param start       the tick of the first packet
     * @param frequency   the ticks between two packets; only meaningful with more than one occurrence
     * @param occurrences how many ticks the packet came in
     * @param path        the place of the packet at each of those ticks, when it was not always the same; {@code null} for a still one
     */
    public record Emitter(PacketParticleEvent event, int copies, int start, int frequency, int occurrences, List<double[]> path)
    {
        /** Whether the place of the packet changed along the run. */
        public boolean moving()
        {
            return this.path != null;
        }

        /** Whether it gives particles off again and again, and not once. */
        public boolean continuous()
        {
            return this.occurrences > 1;
        }

        /** The tick of the last packet. */
        public int last()
        {
            return this.start + (this.occurrences - 1) * this.frequency;
        }

        /** The particles of every packet of one tick. */
        public int particles()
        {
            return this.copies * this.event.particles();
        }

        /** The emitters of a Particle group it takes: the particles of a tick do not fit one when there are many. */
        public int entries()
        {
            return Math.max(1, (this.particles() + ParticleEmitterEntry.MAX_COUNT - 1) / ParticleEmitterEntry.MAX_COUNT);
        }
    }

    /** Why an emitter was started where another of the same particle was running (PS16). */
    public enum Reason
    {
        /** The packet differs from the one of the last emitter in its count, offsets or speed. */
        PACKET,
        /** There was no open path of that packet to go on from (the first of its kind, or the paths had been quiet too long). */
        NO_PATH,
        /** The nearest path was already taken in that tick by another packet that went on from it. */
        TAKEN,
        /** The nearest path has other copies in each tick than the packet. */
        COPIES,
        /** The gap to the last packet of the nearest path is not its rhythm. */
        RHYTHM,
        /** Several sources: a path with one packet only takes the packet of the next tick. */
        FIRST_GAP,
        /** The packet is farther from the nearest path than a packet may move in that gap. */
        STEP,
        /** A path could go on, but another path or packet was too near for the match to be clear. */
        AMBIGUOUS
    }

    /**
     * An open path of the packet that a new packet did not go on from, with why not.
     *
     * @param last        the tick of its last packet
     * @param gap         ticks from that packet to the new one
     * @param interval    its rhythm, 0 when it had one packet
     * @param occurrences how many packets it had
     * @param copies      the identical packets it got in each tick
     * @param distance    blocks from its last place to the new packet
     * @param limit       the most the packet might have moved, in blocks
     * @param verdict     {@code FITS} when the packet could go on from it, or what stopped it
     */
    public record Candidate(int last, int gap, int interval, int occurrences, int copies, double distance, double limit, String verdict)
    {}

    /**
     * A new emitter that started while the open paths of its packet did not take it: what to look at when a trail was cut in two. Kept for
     * the log only; it changes nothing.
     *
     * @param tick       the tick of the first packet of the new emitter
     * @param kindKey    the particle with its arguments
     * @param reason     why the packet did not go on from the nearest path
     * @param sources    how many places of that packet kind there were in the tick
     * @param copies     the identical packets that came at that place in the tick
     * @param candidates the open paths of the packet, nearest first (the first few)
     * @param detail     what differs from the last packet of the particle, for {@link Reason#PACKET}; empty otherwise
     */
    public record Cut(int tick, String kindKey, Reason reason, int sources, int copies, List<Candidate> candidates, String detail)
    {}

    /** The cuts that are kept: a take that cuts more than this is told by its first ones. */
    private static final int MAX_CUTS = 512;
    /** The open paths a cut lists, the nearest first. */
    private static final int MAX_CANDIDATES = 4;

    /** The most a packet may move between two ticks to be the same emitter, in blocks for each tick and over the whole step. */
    private static final double STEP_PER_TICK = 4D;
    private static final double STEP_LIMIT = 16D;
    /**
     * How many ticks a packet may come off the rhythm of its emitter and still be part of it. A packet is stamped with the tick the client
     * was at when it arrived, which does not line up with the server's, so one that comes a tick early or late is the same packet.
     */
    private static final int JITTER = 1;
    /** With several sources of a kind in one tick the step is tighter, so random points do not become a path: blocks for each tick and in all. */
    private static final double MULTI_STEP_PER_TICK = 2D;
    private static final double MULTI_STEP_LIMIT = 8D;
    /**
     * With several sources, the second packet of a path: it has to come in the next tick and not far (blocks), because a packet with
     * nothing to go on from is the likeliest to be a random point that happens to be near another.
     */
    private static final int MULTI_FIRST_GAP = 1;
    private static final double MULTI_FIRST_STEP = 1D;
    /** The second nearest path (or packet) has to be this many times farther than the nearest for the two to be matched. */
    private static final double AMBIGUITY = 1.5D;
    /** A second emitter or packet this near (blocks) to a pair is at its place for all that matters: either match is right, so it is not in doubt. */
    private static final double SWAP_RADIUS = 0.5D;
    /** The most open paths of a kind that are looked at; the oldest is forgotten past it. */
    private static final int OPEN_CAP = 256;
    /** The packets a link among several sources needs before it is taken for a path and not for random points that happen to be near. */
    private static final int CONFIRM = 4;
    /** The ticks after which a path that got no packet is closed. */
    private static final int STALE = ParticleEmitterEntry.MAX_FREQUENCY + 4;

    private static final class Run
    {
        private final PacketParticleEvent event;
        private final int copies;
        private final int start;
        private final List<double[]> places = new ArrayList<>();
        private final List<Integer> ticks = new ArrayList<>();
        private int interval;
        private int occurrences = 1;
        private int last;
        /** Whether it is counted as a one-shot that the pool may deal to a slot. */
        private boolean pooled;
        /**
         * Whether it was linked among several sources and has fewer than {@link #CONFIRM} packets: random points that happen to be near
         * one another look the same, so until enough packets go on from it, it is told back into one-shots when the take ends.
         */
        private boolean tentative;

        private Run(PacketParticleEvent event, int copies, int tick)
        {
            this.event = event;
            this.copies = copies;
            this.start = tick;
            this.last = tick;
            this.places.add(new double[] {event.x(), event.y(), event.z()});
            this.ticks.add(tick);
        }

        private double[] lastPlace()
        {
            return this.places.get(this.places.size() - 1);
        }

        /** The emitters of a Particle group it takes. */
        private int entries()
        {
            return Math.max(1, (this.copies * this.event.particles() + ParticleEmitterEntry.MAX_COUNT - 1) / ParticleEmitterEntry.MAX_COUNT);
        }

        /**
         * How many occurrences the packets that came at a tick are, when they go on from this one, or 0 when they do not. The gap from the
         * last packet is the interval of the emitter give or take twice the {@link #JITTER} (each of the two packets may be a tick off);
         * while the interval is only known from one gap it may be off by as much again. When the packets come so close that two of them can
         * share a tick (every tick, or every second one), several occurrences may come in one: the copies are then a whole number of times
         * the ones of the emitter, and the gap is that many intervals. An emitter with one packet so far takes any gap.
         */
        private int fit(int tick, int copies)
        {
            int gap = tick - this.last;

            if (gap < 1)
            {
                return 0;
            }

            if (this.occurrences == 1)
            {
                return copies == this.copies && gap <= ParticleEmitterEntry.MAX_FREQUENCY ? 1 : 0;
            }

            int slack = (this.occurrences == 2 ? 4 : 2) * JITTER;

            if (copies == this.copies && Math.abs(gap - this.interval) <= slack)
            {
                return 1;
            }

            int times = copies / this.copies;

            return times >= 2 && copies == times * this.copies && (times - 1) * this.interval <= 2 * JITTER && Math.abs(gap - times * this.interval) <= 2 * JITTER ? times : 0;
        }

        /**
         * Adds occurrences that came at a tick. The interval is the one the whole run has had so far, so a first gap that was a tick off
         * is put right by the packets that follow, and the emitter goes off at even ticks whatever the packets were stamped with.
         */
        private void extend(int tick, PacketParticleEvent event, int added)
        {
            for (int i = 0; i < added; i++)
            {
                this.places.add(new double[] {event.x(), event.y(), event.z()});
                this.ticks.add(tick);
                this.occurrences += 1;
            }

            this.interval = Math.max(1, (int) Math.round((double) (tick - this.start) / (this.occurrences - 1)));
            this.last = tick;
        }

        /** The emitters of the run: itself, or the one-shots of a link that not enough packets confirmed. */
        private List<Emitter> emitters()
        {
            if (!this.tentative)
            {
                return List.of(this.emitter());
            }

            List<Emitter> shots = new ArrayList<>();

            for (int i = 0; i < this.places.size(); i++)
            {
                double[] place = this.places.get(i);
                PacketParticleEvent shot = new PacketParticleEvent(this.event.particle(), this.event.arguments(), place[0], place[1], place[2],
                    this.event.offsetX(), this.event.offsetY(), this.event.offsetZ(), this.event.speed(), this.event.count());

                shots.add(new Emitter(shot, this.copies, this.ticks.get(i), 0, 1, null));
            }

            return shots;
        }

        private Emitter emitter()
        {
            boolean moved = false;
            double[] first = this.places.get(0);

            for (double[] place : this.places)
            {
                moved |= place[0] != first[0] || place[1] != first[1] || place[2] != first[2];
            }

            return new Emitter(this.event, this.copies, this.start, this.interval, this.occurrences, moved ? new ArrayList<>(this.places) : null);
        }
    }

    /**
     * What a kind takes once the pool has dealt its one-shot emitters to slots: the emitters that go on in time, each its own, and as many
     * slots as the most one-shots that share a tick.
     */
    private static final class Stats
    {
        private final Map<Integer, Integer> byTick = new HashMap<>();
        /** The entries of the emitters that are not one-shots. */
        private int others;
        /** The one-shots there are now. */
        private int bursts;
        /** The most one-shots that share a tick. */
        private int widest;

        private int slots()
        {
            return this.others + this.widest;
        }
    }

    private final int limit;
    private final List<Run> runs = new ArrayList<>();
    /** The latest emitter of each packet as it came, the one a packet that did not move may go on from. */
    private final Map<PacketParticleEvent, Run> open = new LinkedHashMap<>();
    /** The open emitters of each packet with its place left out: the paths a packet that moved may go on from. */
    private final Map<PacketParticleEvent, List<Run>> openPaths = new LinkedHashMap<>();
    /** The packets of the tick that is being read, with how many of each. */
    private final Map<PacketParticleEvent, Integer> batch = new LinkedHashMap<>();
    /** The emitter of each particle (with its arguments) that got a packet last, which a new emitter of it is told apart from. */
    private final Map<String, Run> lastOfKind = new HashMap<>();
    private final List<Cut> cuts = new ArrayList<>();
    /** What each particle (with its arguments) takes in slots, which a heavy effect is told by. */
    private final Map<String, Stats> stats = new LinkedHashMap<>();
    private int batchTick;
    private int entries;
    private int refused;
    private boolean warned;

    public PacketEmitterMerger(int limit)
    {
        this.limit = Math.max(1, limit);
    }

    public int getLimit()
    {
        return this.limit;
    }

    /** @return the packets refused since the start because the take is full */
    public int getRefused()
    {
        return this.refused;
    }

    /** @return the emitters that started next to another of the same particle, with why; for the log, in the order they started */
    public List<Cut> cuts()
    {
        return List.copyOf(this.cuts);
    }

    /** @return {@code true} once after the first refusal, so the author is told once */
    public boolean takeWarning()
    {
        if (this.refused > 0 && !this.warned)
        {
            this.warned = true;

            return true;
        }

        return false;
    }

    /**
     * Notes a packet at a tick.
     *
     * @return whether the take keeps it; {@code false} when it is full and the packet would need an emitter of its own, which is counted
     */
    public boolean add(int tick, PacketParticleEvent event)
    {
        if (!this.batch.isEmpty() && tick != this.batchTick)
        {
            this.commit();
        }

        if (!this.batch.containsKey(event) && !this.open.containsKey(event) && !this.openPaths.containsKey(event.withoutPlace()) && this.entries + this.batch.size() >= this.limit)
        {
            this.refused += 1;

            return false;
        }

        this.batchTick = tick;
        this.batch.merge(event, 1, Integer::sum);

        return true;
    }

    /** The emitters, once every packet was added; the last tick is closed. */
    public List<Emitter> finish()
    {
        this.commit();

        List<Emitter> emitters = new ArrayList<>(this.runs.size());

        for (Run run : this.runs)
        {
            emitters.addAll(run.emitters());
        }

        return emitters;
    }

    /** @return the slots a particle with its arguments takes so far: the emitters that go on, and the most one-shots that share a tick */
    public int slotsOf(String kindKey)
    {
        Stats found = this.stats.get(kindKey);

        return found == null ? 0 : found.slots();
    }

    /** @return how many one-shot emitters a particle with its arguments has now, each of which costs keys in a pooled slot */
    public int burstsOf(String kindKey)
    {
        Stats found = this.stats.get(kindKey);

        return found == null ? 0 : found.bursts;
    }

    /** Forgets every emitter of a particle with its arguments, and the packets of it that wait for their tick: the caller keeps them. */
    public void drop(String kindKey)
    {
        Stats removed = this.stats.remove(kindKey);

        this.entries -= removed == null ? 0 : removed.slots();
        this.runs.removeIf((run) -> run.event.kindKey().equals(kindKey));
        this.open.values().removeIf((run) -> run.event.kindKey().equals(kindKey));
        this.openPaths.keySet().removeIf((kind) -> kind.kindKey().equals(kindKey));
        this.batch.keySet().removeIf((event) -> event.kindKey().equals(kindKey));
        this.lastOfKind.remove(kindKey);
        this.cuts.removeIf((cut) -> cut.kindKey().equals(kindKey));
    }

    public void clear()
    {
        this.runs.clear();
        this.open.clear();
        this.openPaths.clear();
        this.stats.clear();
        this.batch.clear();
        this.lastOfKind.clear();
        this.cuts.clear();
        this.entries = 0;
        this.refused = 0;
        this.warned = false;
    }

    /**
     * Several packets of one kind at different places in one tick, when the emitter of that kind goes off every tick: the packets that
     * were due in the ticks before came late and are here with this one (there are never more of them than the ticks since its last). They follow the path in the order of the nearest place, each
     * a step from the one before; when they do not, they are left as they are.
     *
     * @return whether they all went on from the path
     */
    private boolean chain(PacketParticleEvent kind, List<PacketParticleEvent> events)
    {
        Run run = this.latest(kind);

        if (run == null || run.occurrences < 2 || run.interval != 1 || this.batchTick <= run.last)
        {
            return false;
        }

        /*
         * Late packets are not more than the ticks that went by since the emitter's last one: with more, the extra ones are another source
         * (two minecarts), and they must not be taken for the packets of one
         */
        int spare = this.batchTick - run.last - events.size();

        if (spare < 0 || spare > 2 * JITTER)
        {
            return false;
        }

        List<PacketParticleEvent> remaining = new ArrayList<>(events);
        List<PacketParticleEvent> ordered = new ArrayList<>();
        double[] from = run.lastPlace();

        for (PacketParticleEvent event : events)
        {
            if (this.batch.get(event) != run.copies)
            {
                return false;
            }
        }

        while (!remaining.isEmpty())
        {
            PacketParticleEvent best = remaining.get(0);

            for (PacketParticleEvent event : remaining)
            {
                if (event.distanceTo(from) < best.distanceTo(from))
                {
                    best = event;
                }
            }

            if (best.distanceTo(from) > STEP_PER_TICK)
            {
                return false;
            }

            ordered.add(best);
            remaining.remove(best);
            from = new double[] {best.x(), best.y(), best.z()};
        }

        for (PacketParticleEvent event : ordered)
        {
            this.grow(run, event, 1);
            this.open.put(event, run);
        }

        return true;
    }

    /** @return the open emitter of a kind that got a packet last, or {@code null} */
    private Run latest(PacketParticleEvent kind)
    {
        Run latest = null;

        for (Run run : this.openPaths.getOrDefault(kind, List.of()))
        {
            if (latest == null || run.last >= latest.last)
            {
                latest = run;
            }
        }

        return latest;
    }

    /** Adds occurrences of the tick that is being read to an emitter, and counts what that does to the slots of its kind. */
    private void grow(Run run, PacketParticleEvent event, int added)
    {
        run.extend(this.batchTick, event, added);
        this.lastOfKind.put(run.event.kindKey(), run);

        if (run.tentative && run.occurrences >= CONFIRM)
        {
            run.tentative = false;
        }

        if (!run.pooled || run.entries() == 1 && (run.occurrences == 1 || run.tentative))
        {
            return;
        }

        Stats stats = this.stats.get(run.event.kindKey());
        int before = stats.slots();
        int sharing = stats.byTick.merge(run.start, -1, Integer::sum);

        run.pooled = false;
        stats.bursts -= 1;
        stats.others += run.entries();

        if (sharing == 0)
        {
            stats.byTick.remove(run.start);
        }

        if (sharing + 1 == stats.widest)
        {
            stats.widest = stats.byTick.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        }

        this.entries += stats.slots() - before;
    }

    /** Counts an emitter that was just made in the slots of its kind, and keeps it among the paths that may go on. */
    private void open(Run run, PacketParticleEvent kind)
    {
        Stats stats = this.stats.computeIfAbsent(run.event.kindKey(), (key) -> new Stats());
        int before = stats.slots();

        if (run.entries() == 1)
        {
            int sharing = stats.byTick.merge(run.start, 1, Integer::sum);

            run.pooled = true;
            stats.bursts += 1;
            stats.widest = Math.max(stats.widest, sharing);
        }
        else
        {
            stats.others += run.entries();
        }

        this.entries += stats.slots() - before;

        List<Run> paths = this.openPaths.computeIfAbsent(kind, (key) -> new ArrayList<>());

        paths.add(run);

        if (paths.size() > OPEN_CAP)
        {
            Run oldest = paths.get(0);

            for (Run candidate : paths)
            {
                if (candidate.last < oldest.last)
                {
                    oldest = candidate;
                }
            }

            paths.remove(oldest);
        }
    }

    /**
     * The open emitters of a kind that the new packets of the tick go on from. The pairs are taken from the nearest on: a packet goes to
     * the nearest emitter that fits, and only when no other emitter or packet that is still free is almost as near, unless the two are
     * at the same place for all that matters ({@link #SWAP_RADIUS}: two minecarts that touch, where either match is right). When it is
     * ambiguous, nothing is merged.
     *
     * @param sources how many places of the kind there are in the tick
     */
    private Map<PacketParticleEvent, Run> match(PacketParticleEvent kind, List<PacketParticleEvent> events, int sources)
    {
        Map<PacketParticleEvent, Run> matched = new HashMap<>();
        List<Run> runs = this.openPaths.get(kind);

        if (runs == null)
        {
            return matched;
        }

        runs.removeIf((run) -> this.batchTick - run.last > STALE);

        /* With one place of the kind in the tick only the one that went off last is a candidate, as it always was */
        if (sources == 1)
        {
            Run latest = this.latest(kind);

            runs = latest == null ? List.of() : List.of(latest);
        }

        double[][] distances = new double[events.size()][runs.size()];
        List<int[]> pairs = new ArrayList<>();

        for (int i = 0; i < events.size(); i++)
        {
            for (int j = 0; j < runs.size(); j++)
            {
                distances[i][j] = this.distance(runs.get(j), events.get(i), sources);

                if (!Double.isInfinite(distances[i][j]))
                {
                    pairs.add(new int[] {i, j});
                }
            }
        }

        pairs.sort(Comparator.comparingDouble((int[] pair) -> distances[pair[0]][pair[1]]));

        boolean[] eventDone = new boolean[events.size()];
        boolean[] runDone = new boolean[runs.size()];

        for (int[] pair : pairs)
        {
            if (eventDone[pair[0]] || runDone[pair[1]])
            {
                continue;
            }

            /* A packet and an emitter that are in doubt are left alone, so neither goes on from anything else */
            eventDone[pair[0]] = true;
            runDone[pair[1]] = true;

            if (!this.ambiguous(distances, pair[0], pair[1], eventDone, runDone))
            {
                matched.put(events.get(pair[0]), runs.get(pair[1]));
            }
        }

        return matched;
    }

    /** @return whether another emitter or packet that is still free is nearly as near as the pair, and not at its place for all that matters */
    private boolean ambiguous(double[][] distances, int event, int run, boolean[] eventDone, boolean[] runDone)
    {
        double near = distances[event][run];

        for (int j = 0; j < runDone.length; j++)
        {
            if (!runDone[j] && this.confusing(distances[event][j], near))
            {
                return true;
            }
        }

        for (int i = 0; i < eventDone.length; i++)
        {
            if (!eventDone[i] && this.confusing(distances[i][run], near))
            {
                return true;
            }
        }

        return false;
    }

    private boolean confusing(double other, double near)
    {
        return other <= AMBIGUITY * near && other > SWAP_RADIUS;
    }

    /** @return the most a packet may move from the last place of an emitter, in blocks */
    private double limit(Run run, int gap, int sources)
    {
        return sources == 1 ? Math.min(STEP_LIMIT, STEP_PER_TICK * Math.max(1, gap))
            : run.occurrences == 1 ? MULTI_FIRST_STEP * Math.max(1, gap) : Math.min(MULTI_STEP_LIMIT, MULTI_STEP_PER_TICK * Math.max(1, gap));
    }

    /** @return how far an emitter is from a packet that may go on from it, or infinity when it may not */
    private double distance(Run run, PacketParticleEvent event, int sources)
    {
        int gap = this.batchTick - run.last;

        /* Among several sources a path that has a rhythm goes on at the rhythm, give or take the jitter of one packet */
        if (run.fit(this.batchTick, this.batch.get(event)) == 0 || sources > 1 && run.occurrences == 1 && gap > MULTI_FIRST_GAP
            || sources > 1 && run.occurrences > 1 && Math.abs(gap - run.interval) > JITTER)
        {
            return Double.POSITIVE_INFINITY;
        }

        double limit = this.limit(run, gap, sources);
        double distance = event.distanceTo(run.lastPlace());

        return distance <= limit ? distance : Double.POSITIVE_INFINITY;
    }

    /**
     * Notes why a packet that starts an emitter did not go on from any open path of its packet, when its particle had been seen before.
     *
     * @param matched the paths the packets of this tick go on from, so a path that a sibling takes is told apart
     */
    private void noteCut(PacketParticleEvent event, PacketParticleEvent kind, int sources, Map<PacketParticleEvent, Run> matched)
    {
        Run previous = this.lastOfKind.get(event.kindKey());

        if (previous == null || this.cuts.size() >= MAX_CUTS)
        {
            return;
        }

        List<Candidate> candidates = new ArrayList<>();

        for (Run run : this.openPaths.getOrDefault(kind, List.of()))
        {
            candidates.add(this.candidate(run, event, sources, matched.containsValue(run)));
        }

        candidates.sort(Comparator.comparingDouble(Candidate::distance));

        Reason reason;
        String detail = "";

        if (candidates.isEmpty())
        {
            boolean differs = !previous.event.withoutPlace().equals(event.withoutPlace());

            reason = differs ? Reason.PACKET : Reason.NO_PATH;
            detail = differs ? differences(previous.event, event) : "";
        }
        else
        {
            /* The nearest path tells why, unless some path could have taken the packet: then the match was not clear */
            reason = candidates.get(0).verdict().equals("FITS") ? Reason.AMBIGUOUS : Reason.valueOf(candidates.get(0).verdict());

            for (Candidate candidate : candidates)
            {
                reason = candidate.verdict().equals("FITS") ? Reason.AMBIGUOUS : reason;
            }
        }

        this.cuts.add(new Cut(this.batchTick, event.kindKey(), reason, sources, this.batch.get(event),
            new ArrayList<>(candidates.subList(0, Math.min(MAX_CANDIDATES, candidates.size()))), detail));
    }

    /** @return how an open path stands to a packet that did not go on from any: the verdict is {@code FITS} when it could have */
    private Candidate candidate(Run run, PacketParticleEvent event, int sources, boolean claimed)
    {
        int copies = this.batch.get(event);
        int gap = this.batchTick - run.last;
        double limit = this.limit(run, gap, sources);
        double distance = event.distanceTo(run.lastPlace());
        String verdict = "FITS";

        if (gap < 1 || claimed)
        {
            verdict = Reason.TAKEN.name();
        }
        else if (run.fit(this.batchTick, copies) == 0)
        {
            verdict = (copies != run.copies ? Reason.COPIES : Reason.RHYTHM).name();
        }
        else if (sources > 1 && run.occurrences == 1 && gap > MULTI_FIRST_GAP)
        {
            verdict = Reason.FIRST_GAP.name();
        }
        else if (sources > 1 && run.occurrences > 1 && Math.abs(gap - run.interval) > JITTER)
        {
            verdict = Reason.RHYTHM.name();
        }
        else if (distance > limit)
        {
            verdict = Reason.STEP.name();
        }

        return new Candidate(run.last, gap, run.occurrences > 1 ? run.interval : 0, run.occurrences, run.copies, distance, limit, verdict);
    }

    /** @return the values in which two packets of one particle differ, as text */
    private static String differences(PacketParticleEvent before, PacketParticleEvent after)
    {
        StringBuilder text = new StringBuilder();

        if (before.count() != after.count())
        {
            text.append("count ").append(before.count()).append("->").append(after.count()).append(' ');
        }

        if (before.speed() != after.speed())
        {
            text.append("speed ").append(before.speed()).append("->").append(after.speed()).append(' ');
        }

        if (before.offsetX() != after.offsetX() || before.offsetY() != after.offsetY() || before.offsetZ() != after.offsetZ())
        {
            text.append("offset (").append(before.offsetX()).append(' ').append(before.offsetY()).append(' ').append(before.offsetZ())
                .append(")->(").append(after.offsetX()).append(' ').append(after.offsetY()).append(' ').append(after.offsetZ()).append(')');
        }

        return text.toString().trim();
    }

    /**
     * The packets of the tick that was read become emitters, or go on from the ones they repeat. A packet goes on from the emitter of the
     * same packet at the same place; failing that, when it is the only packet of its kind in the tick, from the one that was at another
     * place a step away, which makes the path of a moving source.
     */
    private void commit()
    {
        Map<PacketParticleEvent, Integer> kinds = new LinkedHashMap<>();
        Map<PacketParticleEvent, List<PacketParticleEvent>> places = new LinkedHashMap<>();
        Set<PacketParticleEvent> chained = new HashSet<>();

        for (PacketParticleEvent event : this.batch.keySet())
        {
            kinds.merge(event.withoutPlace(), 1, Integer::sum);
            places.computeIfAbsent(event.withoutPlace(), (key) -> new ArrayList<>()).add(event);
        }

        places.forEach((kind, events) ->
        {
            if (events.size() > 1 && this.chain(kind, events))
            {
                chained.addAll(events);
            }
        });
        Map<PacketParticleEvent, List<PacketParticleEvent>> pending = new LinkedHashMap<>();

        this.batch.forEach((event, copies) ->
        {
            if (chained.contains(event))
            {
                return;
            }

            Run run = this.open.get(event);

            if (run != null && run.fit(this.batchTick, copies) > 0 && run.lastPlace()[0] == event.x() && run.lastPlace()[1] == event.y() && run.lastPlace()[2] == event.z())
            {
                this.grow(run, event, run.fit(this.batchTick, copies));
                this.open.put(event, run);
            }
            else
            {
                pending.computeIfAbsent(event.withoutPlace(), (key) -> new ArrayList<>()).add(event);
            }
        });
        pending.forEach((kind, events) ->
        {
            Map<PacketParticleEvent, Run> matched = this.match(kind, events, kinds.get(kind));

            for (PacketParticleEvent event : events)
            {
                Run run = matched.get(event);

                if (run != null)
                {
                    run.tentative |= run.occurrences == 1 && kinds.get(kind) > 1;
                    this.grow(run, event, run.fit(this.batchTick, this.batch.get(event)));
                    this.open.put(event, run);

                    continue;
                }

                this.noteCut(event, kind, kinds.get(kind), matched);

                Run made = new Run(event, this.batch.get(event), this.batchTick);

                this.runs.add(made);
                this.open.put(event, made);
                this.lastOfKind.put(made.event.kindKey(), made);
                this.open(made, kind);
            }
        });
        this.batch.clear();
    }
}
