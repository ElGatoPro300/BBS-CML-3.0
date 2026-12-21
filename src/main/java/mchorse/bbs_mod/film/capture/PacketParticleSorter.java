package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tells the particle packets of a take where they go. Most become the emitters of Particle groups, which the author can edit: one group
 * for each separate effect ({@link EmitterClusters}). An effect that needs more than {@link #HEAVY_EMITTERS} slots once its one-shots are
 * pooled, or too many one-shots (a tornado or a spiral of a plugin: one packet for each point), would be a crowd of tracks, so all of its
 * packets go to a {@link ParticleStream} of its own instead. The decision is made for each effect when the take ends, and not for a whole
 * particle type, so a small effect stays editable next to a big one. No particle is lost on the way. Pure Java.
 */
public final class PacketParticleSorter
{
    /** The slots an effect may need before it is a heavy one. */
    public static final int HEAVY_EMITTERS = 64;
    /** The one-shot emitters of an effect the pool may keep: each costs five keys, so a cloud past this is a stream [not measured]. */
    public static final int MAX_POOLED_BURSTS = 4096;
    /**
     * The slots a particle type may need while the take is recorded before it stops being merged on the way, so the take stays inside its
     * limit; what it was is decided again at the end, for each effect. Only a guard.
     */
    public static final int ONLINE_SLOTS = 512;
    /** The packets a take remembers, so a particle that turns heavy can take with it what came before. */
    public static final int MAX_EVENTS = 400_000;
    /** A packet that was kept, with its tick. */
    private record Kept(int tick, PacketParticleEvent event)
    {}

    /**
     * The stream of an effect.
     *
     * @param particle the type of its particles
     * @param anchor   the block the places of the stream are relative to
     */
    public record StreamPart(String particle, ParticleStream stream, double[] anchor)
    {}

    /**
     * What a take makes.
     *
     * @param groups  the effects that stay editable, each a Particle group
     * @param streams the heavy effects, each a Particle stream
     */
    public record Plan(List<EmitterClusters.Cluster> groups, List<StreamPart> streams)
    {}

    private final PacketEmitterMerger merger;
    private final Map<String, List<Kept>> kept = new LinkedHashMap<>();
    private final Set<String> heavy = new HashSet<>();
    private List<String> joinLines = List.of();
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

        if (!heavyKind && (this.merger.slotsOf(key) > ONLINE_SLOTS || this.merger.burstsOf(key) > MAX_POOLED_BURSTS))
        {
            this.heavy.add(key);
            this.merger.drop(key);
        }

        return true;
    }

    /** @return one line for each trail that the last {@link #plan()} joined (PS17); for the log */
    public List<String> joinLines()
    {
        return this.joinLines;
    }

    /** @return the emitters that started next to another of the same particle, with why (PS16); for the log */
    public List<PacketEmitterMerger.Cut> cuts()
    {
        return this.merger.cuts();
    }

    /** @return the emitters of the effects that stayed editable */
    public List<PacketEmitterMerger.Emitter> finish()
    {
        List<PacketEmitterMerger.Emitter> emitters = new ArrayList<>();

        this.plan().groups().forEach((cluster) -> emitters.addAll(cluster.emitters()));

        return emitters;
    }

    /** @return whether some effect was a heavy one, so a stream is to be made */
    public boolean hasStream()
    {
        return !this.plan().streams().isEmpty();
    }

    /** The groups and the streams of the take, decided effect by effect. */
    public Plan plan()
    {
        List<PacketEmitterMerger.Emitter> emitters = new ArrayList<>(this.merger.finish());

        /* A type that stopped being merged on the way is merged now, from the packets that were kept */
        for (String key : this.heavy)
        {
            PacketEmitterMerger again = new PacketEmitterMerger(Integer.MAX_VALUE);

            for (Kept packet : this.kept.get(key))
            {
                again.add(packet.tick(), packet.event());
            }

            emitters.addAll(again.finish());
        }

        /* A trail that the capture cut in two is one emitter again (PS17) */
        EmitterJoin.Result joined = EmitterJoin.join(emitters);

        emitters.clear();
        emitters.addAll(joined.emitters());
        this.joinLines = joined.lines();

        List<EmitterClusters.Cluster> clusters = EmitterClusters.splitAll(emitters);
        boolean[] isHeavy = new boolean[clusters.size()];
        List<EmitterClusters.Cluster> groups = new ArrayList<>();
        boolean any = false;

        for (int i = 0; i < clusters.size(); i++)
        {
            List<PacketEmitterMerger.Emitter> cluster = clusters.get(i).emitters();
            long bursts = cluster.stream().filter(EmitterPool::poolable).count();

            isHeavy[i] = EmitterPool.count(cluster) > HEAVY_EMITTERS || bursts > MAX_POOLED_BURSTS;
            any |= isHeavy[i];

            if (!isHeavy[i])
            {
                groups.add(clusters.get(i));
            }
        }

        return new Plan(EmitterClusters.cap(groups, emitters), any ? this.streams(clusters, isHeavy) : List.of());
    }

    /** The packets of the heavy clusters, each cluster in a stream of its own. */
    private List<StreamPart> streams(List<EmitterClusters.Cluster> clusters, boolean[] isHeavy)
    {
        List<Kept> all = new ArrayList<>();

        this.kept.values().forEach(all::addAll);

        int[] owner = EmitterEvents.assign(clusters, all.size(), (i) -> all.get(i).event(), (i) -> all.get(i).tick());
        Map<Integer, List<Kept>> byCluster = new LinkedHashMap<>();

        for (int i = 0; i < owner.length; i++)
        {
            if (owner[i] >= 0 && isHeavy[owner[i]])
            {
                byCluster.computeIfAbsent(owner[i], (key) -> new ArrayList<>()).add(all.get(i));
            }
        }

        List<StreamPart> parts = new ArrayList<>();

        byCluster.forEach((index, packets) -> parts.add(this.part(clusters.get(index).particle(), packets)));

        return parts;
    }

    private StreamPart part(String particle, List<Kept> packets)
    {
        Kept first = packets.get(0);

        for (Kept packet : packets)
        {
            first = packet.tick() < first.tick() ? packet : first;
        }

        double[] anchor = {Math.floor(first.event().x()), Math.floor(first.event().y()), Math.floor(first.event().z())};
        Map<String, Integer> indices = new LinkedHashMap<>();
        List<ParticleStream.Kind> kinds = new ArrayList<>();
        List<ParticleStream.Event> events = new ArrayList<>();

        for (Kept packet : packets)
        {
            PacketParticleEvent event = packet.event();
            Integer index = indices.get(event.kindKey());

            if (index == null)
            {
                index = kinds.size();
                indices.put(event.kindKey(), index);
                kinds.add(new ParticleStream.Kind(event.particle(), event.arguments()));
            }

            events.add(new ParticleStream.Event(packet.tick(), index, (float) (event.x() - anchor[0]), (float) (event.y() - anchor[1]), (float) (event.z() - anchor[2]),
                event.offsetX(), event.offsetY(), event.offsetZ(), event.speed(), event.count()));
        }

        return new StreamPart(particle, ParticleStream.of(kinds, events), anchor);
    }

    public void clear()
    {
        this.merger.clear();
        this.kept.clear();
        this.heavy.clear();
        this.joinLines = List.of();
        this.stored = 0;
        this.refused = 0;
        this.warned = false;
    }
}
