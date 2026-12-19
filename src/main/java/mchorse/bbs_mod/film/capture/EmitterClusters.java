package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits the emitters of a take into the groups of separate effects (a fire tornado and a cloud tornado, two campfires far apart): by
 * the type of particle, and inside a type by closeness in space. Time is not a link. No emitter is lost or changed, and the order of the
 * take is kept inside each cluster. Pure Java.
 */
public final class EmitterClusters
{
    /** How far apart (blocks) the boxes of two emitters of a type may be and still be one effect [not measured]. */
    public static final double DISTANCE = 8D;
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

    /** @return the clusters of the emitters, in the order of their first tick; one cluster when there is only one effect */
    public static List<Cluster> split(List<PacketEmitterMerger.Emitter> emitters)
    {
        Map<String, List<PacketEmitterMerger.Emitter>> byType = new LinkedHashMap<>();

        for (PacketEmitterMerger.Emitter emitter : emitters)
        {
            byType.computeIfAbsent(emitter.event().particle(), (key) -> new ArrayList<>()).add(emitter);
        }

        List<Cluster> clusters = new ArrayList<>();

        byType.forEach((particle, group) -> clusters.addAll(byDistance(particle, group)));

        if (clusters.size() > MAX_GROUPS)
        {
            clusters.sort(Comparator.comparingInt((Cluster cluster) -> cluster.emitters().size()).reversed());

            List<PacketEmitterMerger.Emitter> rest = new ArrayList<>();

            for (Cluster cluster : clusters.subList(MAX_GROUPS - 1, clusters.size()))
            {
                rest.addAll(cluster.emitters());
            }

            rest.sort(Comparator.comparingInt((PacketEmitterMerger.Emitter emitter) -> emitters.indexOf(emitter)));

            List<Cluster> kept = new ArrayList<>(clusters.subList(0, MAX_GROUPS - 1));

            kept.add(new Cluster("", rest));
            clusters.clear();
            clusters.addAll(kept);
        }

        clusters.sort(Comparator.comparingInt(Cluster::firstTick));

        return clusters;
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
                if (near(boxes[i], boxes[j]))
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
