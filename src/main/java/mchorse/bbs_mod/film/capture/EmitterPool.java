package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deals the one-shot emitters of a take to slots, so a cloud of random points does not need an emitter for each point. One-shots that give
 * the same packet off (the same everything but the place) and the same number of copies can share a slot when they go off at different
 * ticks; the slots a signature needs are the most one-shots that go off at one tick. A slot goes to a place, fires and goes to the next
 * one, which the writer says with the keys of the emitter. Emitters that go on in time (continuous or moving) keep their own. Pure Java.
 */
public final class EmitterPool
{
    /**
     * Emitters that share a slot, in the order of their tick.
     *
     * @param bursts the one-shots; no two of them at the same tick
     */
    public record Slot(List<PacketEmitterMerger.Emitter> bursts)
    {
        /** The tick of the last burst. */
        public int last()
        {
            return this.bursts.get(this.bursts.size() - 1).start();
        }
    }

    private record Signature(PacketParticleEvent kind, int copies)
    {}

    private EmitterPool()
    {}

    /** @return whether an emitter is a one-shot that fits in a slot: one occurrence, at a still place, in one entry of the group */
    public static boolean poolable(PacketEmitterMerger.Emitter emitter)
    {
        return emitter.occurrences() == 1 && !emitter.moving() && emitter.entries() == 1;
    }

    /** @return the slots the one-shots among the emitters need, in the order of their first burst; the others are not in them */
    public static List<Slot> deal(List<PacketEmitterMerger.Emitter> emitters)
    {
        Map<Signature, List<PacketEmitterMerger.Emitter>> bySignature = new LinkedHashMap<>();

        for (PacketEmitterMerger.Emitter emitter : emitters)
        {
            if (poolable(emitter))
            {
                bySignature.computeIfAbsent(new Signature(emitter.event().withoutPlace(), emitter.copies()), (key) -> new ArrayList<>()).add(emitter);
            }
        }

        List<Slot> slots = new ArrayList<>();

        for (List<PacketEmitterMerger.Emitter> group : bySignature.values())
        {
            List<PacketEmitterMerger.Emitter> sorted = new ArrayList<>(group);
            List<Slot> mine = new ArrayList<>();

            sorted.sort((a, b) -> Integer.compare(a.start(), b.start()));

            for (PacketEmitterMerger.Emitter burst : sorted)
            {
                Slot found = null;

                for (Slot slot : mine)
                {
                    if (slot.last() < burst.start())
                    {
                        found = slot;

                        break;
                    }
                }

                if (found == null)
                {
                    found = new Slot(new ArrayList<>());
                    mine.add(found);
                }

                found.bursts().add(burst);
            }

            slots.addAll(mine);
        }

        slots.sort((a, b) -> Integer.compare(a.bursts().get(0).start(), b.bursts().get(0).start()));

        return slots;
    }

    /** @return how many emitters a group needs for these: the slots of the one-shots, and one for each of the rest */
    public static int count(List<PacketEmitterMerger.Emitter> emitters)
    {
        int others = 0;

        for (PacketEmitterMerger.Emitter emitter : emitters)
        {
            others += poolable(emitter) ? 0 : emitter.entries();
        }

        return others + deal(emitters).size();
    }
}
