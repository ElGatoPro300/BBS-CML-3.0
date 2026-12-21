package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits the emitters of a take into the groups of separate effects (a fire tornado and a cloud tornado, two campfires far apart): by
 * the type of particle, and inside a type by closeness in space over time: two emitters are one effect when they are near during at least
 * half of the ticks they are both on, or, when they are never on together, when the boxes of their places are near. No emitter is lost or
 * changed, and the order of the take is kept inside each cluster. Pure Java.
 */
public final class EmitterClusters
{
    /** How far apart (blocks) the boxes of two emitters of a type may be and still be one effect [not measured]. */
    public static final double DISTANCE = 8D;
    /** The share of the ticks two emitters are both on that they have to be near for in order to be one effect. */
    public static final double SHARE = 0.5D;
    /** The most ticks looked at for a pair: the shared ticks are sampled evenly past it. */
    private static final int SAMPLES = 64;
    /** The most groups a take makes: past it the smallest clusters are joined into one. */
    public static final int MAX_GROUPS = 16;

    /**
     * One effect.
     *
     * @param particle the type of its particles, or an empty text for the clusters that were joined
     */
    public record Cluster(String particle, List<PacketEmitterMerger.Emitter> emitters)
    {
        private int firstTick()
        {
            int first = Integer.MAX_VALUE;

            for (PacketEmitterMerger.Emitter emitter : this.emitters)
            {
                first = Math.min(first, emitter.start());
            }

            return first;
        }
    }

    private EmitterClusters()
    {}

    /** @return the clusters of the emitters, in the order of their first tick, as many as there are effects */
    public static List<Cluster> splitAll(List<PacketEmitterMerger.Emitter> emitters)
    {
        Map<String, List<PacketEmitterMerger.Emitter>> byType = new LinkedHashMap<>();

        for (PacketEmitterMerger.Emitter emitter : emitters)
        {
            byType.computeIfAbsent(emitter.event().particle(), (key) -> new ArrayList<>()).add(emitter);
        }

        List<Cluster> clusters = new ArrayList<>();

        byType.forEach((particle, group) -> clusters.addAll(byDistance(particle, group)));
        clusters.sort(Comparator.comparingInt(Cluster::firstTick));

        return clusters;
    }

    /** @return the clusters of the emitters held to {@link #MAX_GROUPS}: the smallest are joined into one past it */
    public static List<Cluster> split(List<PacketEmitterMerger.Emitter> emitters)
    {
        return cap(splitAll(emitters), emitters);
    }

    /**
     * @param clusters the clusters to hold to {@link #MAX_GROUPS}
     * @param order    the emitters in the order of the take, which the joined cluster keeps
     */
    public static List<Cluster> cap(List<Cluster> clusters, List<PacketEmitterMerger.Emitter> order)
    {
        if (clusters.size() <= MAX_GROUPS)
        {
            return clusters;
        }

        List<Cluster> sorted = new ArrayList<>(clusters);

        sorted.sort(Comparator.comparingInt((Cluster cluster) -> cluster.emitters().size()).reversed());

        List<PacketEmitterMerger.Emitter> rest = new ArrayList<>();

        for (Cluster cluster : sorted.subList(MAX_GROUPS - 1, sorted.size()))
        {
            rest.addAll(cluster.emitters());
        }

        rest.sort(Comparator.comparingInt((PacketEmitterMerger.Emitter emitter) -> order.indexOf(emitter)));

        List<Cluster> kept = new ArrayList<>(sorted.subList(0, MAX_GROUPS - 1));

        kept.add(new Cluster("", rest));
        kept.sort(Comparator.comparingInt(Cluster::firstTick));

        return kept;
    }

    /** The box of every place an emitter is at: min x, y, z, then max x, y, z. */
    private static double[] box(PacketEmitterMerger.Emitter emitter)
    {
        PacketParticleEvent event = emitter.event();
        double[] box = {event.x(), event.y(), event.z(), event.x(), event.y(), event.z()};

        if (emitter.moving())
        {
            for (double[] place : emitter.path())
            {
                for (int axis = 0; axis < 3; axis++)
                {
                    box[axis] = Math.min(box[axis], place[axis]);
                    box[axis + 3] = Math.max(box[axis + 3], place[axis]);
                }
            }
        }

        return box;
    }

    /** @return where an emitter is at a tick: its one place, or the place of its path nearest to that tick */
    private static double[] placeAt(PacketEmitterMerger.Emitter emitter, int tick)
    {
        if (!emitter.moving() || emitter.frequency() <= 0)
        {
            PacketParticleEvent event = emitter.event();

            return emitter.moving() ? emitter.path().get(0) : new double[] {event.x(), event.y(), event.z()};
        }

        int index = (int) Math.round((tick - emitter.start()) / (double) emitter.frequency());

        return emitter.path().get(Math.max(0, Math.min(emitter.path().size() - 1, index)));
    }

    /** Whether two emitters whose boxes are near are one effect: near for {@link #SHARE} of the ticks they share; with none, as near as the boxes. */
    private static boolean linked(PacketEmitterMerger.Emitter a, PacketEmitterMerger.Emitter b)
    {
        int from = Math.max(a.start(), b.start());
        int to = Math.min(a.last(), b.last());

        if (from > to)
        {
            return true;
        }

        int span = to - from + 1;
        int samples = Math.min(span, SAMPLES);
        int close = 0;

        for (int i = 0; i < samples; i++)
        {
            int tick = samples == 1 ? from : from + (int) ((long) i * (span - 1) / (samples - 1));
            double[] one = placeAt(a, tick);
            double[] other = placeAt(b, tick);
            double dx = one[0] - other[0];
            double dy = one[1] - other[1];
            double dz = one[2] - other[2];

            if (dx * dx + dy * dy + dz * dz <= DISTANCE * DISTANCE)
            {
                close += 1;
            }
        }

        return close >= samples * SHARE;
    }

    private static boolean near(double[] a, double[] b)
    {
        for (int axis = 0; axis < 3; axis++)
        {
            if (a[axis] - DISTANCE > b[axis + 3] || b[axis] - DISTANCE > a[axis + 3])
            {
                return false;
            }
        }

        return true;
    }

    private static int find(int[] parent, int index)
    {
        while (parent[index] != index)
        {
            parent[index] = parent[parent[index]];
            index = parent[index];
        }

        return index;
    }

    private static List<Cluster> byDistance(String particle, List<PacketEmitterMerger.Emitter> group)
    {
        int size = group.size();
        int[] parent = new int[size];
        double[][] boxes = new double[size][];

        for (int i = 0; i < size; i++)
        {
            parent[i] = i;
            boxes[i] = box(group.get(i));
        }

        for (int i = 0; i < size; i++)
        {
            for (int j = i + 1; j < size; j++)
            {
                if (near(boxes[i], boxes[j]) && linked(group.get(i), group.get(j)))
                {
                    parent[find(parent, j)] = find(parent, i);
                }
            }
        }

        Map<Integer, List<PacketEmitterMerger.Emitter>> roots = new LinkedHashMap<>();

        for (int i = 0; i < size; i++)
        {
            roots.computeIfAbsent(find(parent, i), (key) -> new ArrayList<>()).add(group.get(i));
        }

        List<Cluster> clusters = new ArrayList<>();

        roots.values().forEach((emitters) -> clusters.add(new Cluster(particle, emitters)));

        return clusters;
    }
}
