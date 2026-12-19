package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;

/**
 * Finds which cluster of emitters each packet went into. A packet's place is copied into its emitter, so the search is by the exact place
 * of the packet and the ticks of the emitter, give or take a few. Pure Java.
 */
public final class EmitterEvents
{
    /** The ticks around the ones of an emitter a packet may be at and still be one of its own. */
    private static final int WINDOW = 4;

    /** Where a packet was: its type and place. */
    private record Spot(String kind, double x, double y, double z)
    {}

    /** An emitter that was at a place, in a cluster, between two ticks. */
    private record Window(int cluster, int from, int to)
    {}

    private EmitterEvents()
    {}

    /**
     * @param count how many packets there are
     * @param event the packet at a position
     * @param tick  the tick of the packet at a position
     * @return for each packet the position of the cluster that has it, or -1 for one that none has
     */
    public static int[] assign(List<EmitterClusters.Cluster> clusters, int count, IntFunction<PacketParticleEvent> event, IntUnaryOperator tick)
    {
        Map<Spot, List<Window>> spots = new HashMap<>();

        for (int i = 0; i < clusters.size(); i++)
        {
            for (PacketEmitterMerger.Emitter emitter : clusters.get(i).emitters())
            {
                Window window = new Window(i, emitter.start() - WINDOW, emitter.last() + WINDOW);
                String kind = emitter.event().kindKey();

                if (emitter.moving())
                {
                    emitter.path().forEach((place) -> spots.computeIfAbsent(new Spot(kind, place[0], place[1], place[2]), (key) -> new ArrayList<>()).add(window));
                }
                else
                {
                    PacketParticleEvent first = emitter.event();

                    spots.computeIfAbsent(new Spot(kind, first.x(), first.y(), first.z()), (key) -> new ArrayList<>()).add(window);
                }
            }
        }

        int[] owner = new int[count];

        for (int i = 0; i < count; i++)
        {
            PacketParticleEvent packet = event.apply(i);
            int at = tick.applyAsInt(i);

            owner[i] = -1;

            for (Window window : spots.getOrDefault(new Spot(packet.kindKey(), packet.x(), packet.y(), packet.z()), List.of()))
            {
                if (at >= window.from() && at <= window.to())
                {
                    owner[i] = window.cluster();

                    break;
                }
            }
        }

        return owner;
    }
}
