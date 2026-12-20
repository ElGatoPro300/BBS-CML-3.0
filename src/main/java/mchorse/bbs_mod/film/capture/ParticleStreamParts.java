package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The separate effects inside what a stream plays (a fire tornado and a cloud tornado, two campfires far apart), so one of them can be
 * taken out of the stream. The events that play are merged as a take is, the emitters are clustered by type and closeness, and each event
 * goes to the cluster that has it. Pure Java.
 */
public final class ParticleStreamParts
{
    /**
     * One effect.
     *
     * @param particle the type of its particles
     * @param events   how many events of the stream it has
     * @param center   the middle of its places, relative to the anchor of the stream
     */
    public record Part(String particle, int events, double[] center)
    {}

    private final List<Part> parts;
    private final int[] owner;

    private ParticleStreamParts(List<Part> parts, int[] owner)
    {
        this.parts = parts;
        this.owner = owner;
    }

    /**
     * @param accepts whether a particle type plays
     * @param from    the first tick of the stream that plays
     * @param to      the last tick of the stream that plays, 0 for no end
     */
    public static ParticleStreamParts of(ParticleStream stream, Predicate<String> accepts, int from, int to)
    {
        PacketEmitterMerger merger = new PacketEmitterMerger(Integer.MAX_VALUE);

        for (int i = 0; i < stream.size(); i++)
        {
            if (ParticleStreamBridge.plays(stream, i, accepts, from, to))
            {
                merger.add(stream.get(i).tick(), ParticleStreamBridge.packet(stream, i));
            }
        }

        List<EmitterClusters.Cluster> clusters = EmitterClusters.splitAll(merger.finish());
        int[] owner = EmitterEvents.assign(clusters, stream.size(), (i) -> ParticleStreamBridge.packet(stream, i), (i) -> stream.get(i).tick());
        double[][] sums = new double[clusters.size()][4];

        for (int i = 0; i < owner.length; i++)
        {
            if (owner[i] >= 0 && ParticleStreamBridge.plays(stream, i, accepts, from, to))
            {
                ParticleStream.Event event = stream.get(i);
                double[] sum = sums[owner[i]];

                sum[0] += event.x();
                sum[1] += event.y();
                sum[2] += event.z();
                sum[3] += 1D;
            }
            else
            {
                owner[i] = -1;
            }
        }

        /* Only the clusters that have events are parts; the position of a part is its place in this list */
        int[] position = new int[clusters.size()];
        List<Part> parts = new ArrayList<>();

        for (int i = 0; i < clusters.size(); i++)
        {
            position[i] = -1;

            if (sums[i][3] > 0D)
            {
                position[i] = parts.size();
                parts.add(new Part(clusters.get(i).particle(), (int) sums[i][3], new double[] {sums[i][0] / sums[i][3], sums[i][1] / sums[i][3], sums[i][2] / sums[i][3]}));
            }
        }

        for (int i = 0; i < owner.length; i++)
        {
            owner[i] = owner[i] < 0 ? -1 : position[owner[i]];
        }

        return new ParticleStreamParts(parts, owner);
    }

    public List<Part> parts()
    {
        return this.parts;
    }

    /** @return the position of the part that has an event of the stream, or -1 for one that plays in none */
    public int ownerOf(int event)
    {
        return event >= 0 && event < this.owner.length ? this.owner[event] : -1;
    }
}
