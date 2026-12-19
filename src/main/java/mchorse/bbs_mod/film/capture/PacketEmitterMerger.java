package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;

import java.util.ArrayList;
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
 * way each time, is the same emitter with a path of places (a looped command on something that moves). A packet at another distance, with
 * another count or with anything different, starts an emitter of its own; when in doubt, it is not merged. Pure Java.</p>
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

    /** The most a packet may move between two ticks to be the same emitter, in blocks for each tick and over the whole step. */
    private static final double STEP_PER_TICK = 4D;
    private static final double STEP_LIMIT = 16D;
    /**
     * How many ticks a packet may come off the rhythm of its emitter and still be part of it. A packet is stamped with the tick the client
     * was at when it arrived, which does not line up with the server's, so one that comes a tick early or late is the same packet.
     */
    private static final int JITTER = 1;

    private static final class Run
    {
        private final PacketParticleEvent event;
        private final int copies;
        private final int start;
        private final List<double[]> places = new ArrayList<>();
        private int interval;
        private int occurrences = 1;
        private int last;

        private Run(PacketParticleEvent event, int copies, int tick)
        {
            this.event = event;
            this.copies = copies;
            this.start = tick;
            this.last = tick;
            this.places.add(new double[] {event.x(), event.y(), event.z()});
        }

        private double[] lastPlace()
        {
            return this.places.get(this.places.size() - 1);
        }

        /** Whether a packet at the tick that has moved is near enough to be the same source. */
        private boolean near(PacketParticleEvent event, int tick)
        {
            return event.distanceTo(this.lastPlace()) <= Math.min(STEP_LIMIT, STEP_PER_TICK * Math.max(1, tick - this.last));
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
                this.occurrences += 1;
            }

            this.interval = Math.max(1, (int) Math.round((double) (tick - this.start) / (this.occurrences - 1)));
            this.last = tick;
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

    private final int limit;
    private final List<Run> runs = new ArrayList<>();
    /** The latest emitter of each packet as it came, the one a packet that did not move may go on from. */
    private final Map<PacketParticleEvent, Run> open = new LinkedHashMap<>();
    /** The latest emitter of each packet with its place left out, the one a packet that moved may go on from. */
    private final Map<PacketParticleEvent, Run> openPaths = new LinkedHashMap<>();
    /** The packets of the tick that is being read, with how many of each. */
    private final Map<PacketParticleEvent, Integer> batch = new LinkedHashMap<>();
    /** How many emitters each particle (with its arguments) has made, which a heavy effect is told by. */
    private final Map<String, Integer> kindRuns = new LinkedHashMap<>();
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
            emitters.add(run.emitter());
        }

        return emitters;
    }

    /** @return how many emitters a particle with its arguments has made so far */
    public int runsOf(String kindKey)
    {
        return this.kindRuns.getOrDefault(kindKey, 0);
    }

    /** Forgets every emitter of a particle with its arguments, and the packets of it that wait for their tick: the caller keeps them. */
    public void drop(String kindKey)
    {
        this.runs.removeIf((run) ->
        {
            boolean dropped = run.event.kindKey().equals(kindKey);

            if (dropped)
            {
                this.entries -= run.emitter().entries();
            }

            return dropped;
        });
        this.open.values().removeIf((run) -> run.event.kindKey().equals(kindKey));
        this.openPaths.values().removeIf((run) -> run.event.kindKey().equals(kindKey));
        this.batch.keySet().removeIf((event) -> event.kindKey().equals(kindKey));
        this.kindRuns.remove(kindKey);
    }

    public void clear()
    {
        this.runs.clear();
        this.open.clear();
        this.openPaths.clear();
        this.kindRuns.clear();
        this.batch.clear();
        this.entries = 0;
        this.refused = 0;
        this.warned = false;
    }

    /**
     * Several packets of one kind at different places in one tick, when the emitter of that kind goes off every tick: the packets that
     * were due in the ticks before came late and are here with this one. They follow the path in the order of the nearest place, each
     * a step from the one before; when they do not, they are left as they are.
     *
     * @return whether they all went on from the path
     */
    private boolean chain(PacketParticleEvent kind, List<PacketParticleEvent> events)
    {
        Run run = this.openPaths.get(kind);

        if (run == null || run.occurrences < 2 || run.interval != 1 || this.batchTick <= run.last || Math.abs(this.batchTick - run.last - events.size()) > 2 * JITTER)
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
            run.extend(this.batchTick, event, 1);
            this.open.put(event, run);
        }

        this.openPaths.put(kind, run);

        return true;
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
        this.batch.forEach((event, copies) ->
        {
            if (chained.contains(event))
            {
                return;
            }

            PacketParticleEvent kind = event.withoutPlace();
            Run run = this.open.get(event);

            if (run == null || run.fit(this.batchTick, copies) == 0 || run.lastPlace()[0] != event.x() || run.lastPlace()[1] != event.y() || run.lastPlace()[2] != event.z())
            {
                run = kinds.get(kind) == 1 ? this.openPaths.get(kind) : null;

                if (run != null && (run.fit(this.batchTick, copies) == 0 || !run.near(event, this.batchTick)))
                {
                    run = null;
                }
            }

            if (run != null)
            {
                run.extend(this.batchTick, event, run.fit(this.batchTick, copies));
                this.open.put(event, run);
                this.openPaths.put(kind, run);

                return;
            }

            Run made = new Run(event, copies, this.batchTick);

            this.runs.add(made);
            this.open.put(event, made);
            this.openPaths.put(kind, made);
            this.kindRuns.merge(event.kindKey(), 1, Integer::sum);
            this.entries += made.emitter().entries();
        });
        this.batch.clear();
    }
}
