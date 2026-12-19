package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tells the particle packets of a take where they go. Most become the emitters of a Particle group, which the author can edit. A particle
 * that needs more slots than {@link #HEAVY_EMITTERS} once its one-shots are pooled (a tornado or a spiral of a plugin: one packet for
 * each point), or too many one-shots, would be a crowd of tracks, so all of its packets, also the ones that were already merged, go to a {@link ParticleStream} instead. No particle is
 * lost on the way. Pure Java.
 */
public final class PacketParticleSorter
{
    /** The emitters a particle may make before it is a heavy effect. */
    public static final int HEAVY_EMITTERS = 64;
    /** The one-shot emitters of a particle the pool may keep: each costs five keys, so a cloud past this is a stream [not measured]. */
    public static final int MAX_POOLED_BURSTS = 4096;
    /** The packets a take remembers, so a particle that turns heavy can take with it what came before. */
    public static final int MAX_EVENTS = 400_000;

    /** A packet that was kept, with its tick. */
    private record Kept(int tick, PacketParticleEvent event)
    {}

    private final PacketEmitterMerger merger;
    private final Map<String, List<Kept>> kept = new LinkedHashMap<>();
    private final Set<String> heavy = new HashSet<>();
    private int stored;
    private int refused;
    private boolean warned;

    public PacketParticleSorter(int limit)
    {
        this.merger = new PacketEmitterMerger(limit);
    }

    public int getLimit()
    {
        return this.merger.getLimit();
    }

    /** @return the packets refused since the start because the take is full, of the emitters or of the stream */
    public int getRefused()
    {
        return this.merger.getRefused() + this.refused;
    }

    /** @return {@code true} once after the first refusal */
    public boolean takeWarning()
    {
        boolean merged = this.merger.takeWarning();

        if (this.refused > 0 && !this.warned)
        {
            this.warned = true;

            return true;
        }

        return merged;
    }

    /** @return whether the take keeps the packet; {@code false} when it is full */
    public boolean add(int tick, PacketParticleEvent event)
    {
        String key = event.kindKey();
        boolean heavyKind = this.heavy.contains(key);

        if (this.stored >= MAX_EVENTS * (heavyKind ? 2 : 1))
        {
            this.refused += 1;

            return false;
        }

        if (!heavyKind && !this.merger.add(tick, event))
        {
            return false;
        }

        this.kept.computeIfAbsent(key, (id) -> new ArrayList<>()).add(new Kept(tick, event));
        this.stored += 1;

        if (!heavyKind && (this.merger.slotsOf(key) > HEAVY_EMITTERS || this.merger.burstsOf(key) > MAX_POOLED_BURSTS))
        {
            this.heavy.add(key);
            this.merger.drop(key);
        }

        return true;
    }

    /** @return the emitters of the particles that stayed editable */
    public List<PacketEmitterMerger.Emitter> finish()
    {
        return this.merger.finish();
    }

    /** @return whether some particle was a heavy effect, so a stream is to be made */
    public boolean hasStream()
    {
        return !this.heavy.isEmpty();
    }

    /**
     * The stream of the heavy particles.
     *
     * @param anchor where the replay of the stream is, which the places are relative to
     */
    public ParticleStream stream(double[] anchor)
    {
        List<ParticleStream.Kind> kinds = new ArrayList<>();
        List<ParticleStream.Event> events = new ArrayList<>();

        for (Map.Entry<String, List<Kept>> entry : this.kept.entrySet())
        {
            if (!this.heavy.contains(entry.getKey()))
            {
                continue;
            }

            PacketParticleEvent first = entry.getValue().get(0).event();
            int index = kinds.size();

            kinds.add(new ParticleStream.Kind(first.particle(), first.arguments()));

            for (Kept packet : entry.getValue())
            {
                PacketParticleEvent event = packet.event();

                events.add(new ParticleStream.Event(packet.tick(), index, (float) (event.x() - anchor[0]), (float) (event.y() - anchor[1]), (float) (event.z() - anchor[2]),
                    event.offsetX(), event.offsetY(), event.offsetZ(), event.speed(), event.count()));
            }
        }

        return ParticleStream.of(kinds, events);
    }

    /** @return the block the first packet of the stream is at, like the anchor of a group */
    public double[] streamAnchor()
    {
        long first = Long.MAX_VALUE;
        double[] anchor = new double[3];

        for (Map.Entry<String, List<Kept>> entry : this.kept.entrySet())
        {
            if (!this.heavy.contains(entry.getKey()))
            {
                continue;
            }

            for (Kept packet : entry.getValue())
            {
                if (packet.tick() < first)
                {
                    first = packet.tick();
                    anchor = new double[] {Math.floor(packet.event().x()), Math.floor(packet.event().y()), Math.floor(packet.event().z())};
                }
            }
        }

        return anchor;
    }

    public void clear()
    {
        this.merger.clear();
        this.kept.clear();
        this.heavy.clear();
        this.stored = 0;
        this.refused = 0;
        this.warned = false;
    }
}
