package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the particle packets of a take into the emitters of a Particle group, without losing a particle: the particles of a packet are
 * never fewer in the emitters than in the packet, and only what repeats <em>exactly</em> is stored once.
 *
 * <p>Two things are merged, and nothing else. Packets of one tick that are the same in every value are one emitter with the particles
 * of all of them (the same draws, added). The same packet at ticks that are all the same distance apart is one continuous emitter that
 * starts at the first and goes on while they come (a looped command). A packet at another distance, with another count or with
 * anything different, starts an emitter of its own; when in doubt, it is not merged. Pure Java.</p>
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
     */
    public record Emitter(PacketParticleEvent event, int copies, int start, int frequency, int occurrences)
    {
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

    private static final class Run
    {
        private final PacketParticleEvent event;
        private final int copies;
        private final int start;
        private int interval;
        private int occurrences = 1;
        private int last;

        private Run(PacketParticleEvent event, int copies, int tick)
        {
            this.event = event;
            this.copies = copies;
            this.start = tick;
            this.last = tick;
        }

        /** Whether a packet that came at the tick goes on from this one. */
        private boolean goesOn(int tick)
        {
            int gap = tick - this.last;

            return this.occurrences == 1 ? gap >= 1 && gap <= ParticleEmitterEntry.MAX_FREQUENCY : gap == this.interval;
        }

        private void extend(int tick)
        {
            if (this.occurrences == 1)
            {
                this.interval = tick - this.last;
            }

            this.occurrences += 1;
            this.last = tick;
        }

        private Emitter emitter()
        {
            return new Emitter(this.event, this.copies, this.start, this.interval, this.occurrences);
        }
    }

    private final int limit;
    private final List<Run> runs = new ArrayList<>();
    /** The latest emitter of each packet, the one a new packet may go on from. */
    private final Map<PacketParticleEvent, Run> open = new LinkedHashMap<>();
    /** The packets of the tick that is being read, with how many of each. */
    private final Map<PacketParticleEvent, Integer> batch = new LinkedHashMap<>();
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

        if (!this.batch.containsKey(event) && !this.open.containsKey(event) && this.entries + this.batch.size() >= this.limit)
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

    public void clear()
    {
        this.runs.clear();
        this.open.clear();
        this.batch.clear();
        this.entries = 0;
        this.refused = 0;
        this.warned = false;
    }

    /** The packets of the tick that was read become emitters, or go on from the ones they repeat. */
    private void commit()
    {
        this.batch.forEach((event, copies) ->
        {
            Run run = this.open.get(event);

            if (run != null && run.copies == copies && run.goesOn(this.batchTick))
            {
                run.extend(this.batchTick);

                return;
            }

            Run made = new Run(event, copies, this.batchTick);

            this.runs.add(made);
            this.open.put(event, made);
            this.entries += made.emitter().entries();
        });
        this.batch.clear();
    }
}
