package mchorse.bbs_mod.film.replays.runtime;

import java.util.Comparator;
import java.util.PriorityQueue;

/** Assigns non-overlapping layers for chronologically ordered recorded events. */
public final class RecordedClipLayers
{
    private final PriorityQueue<Busy> busy = new PriorityQueue<>(Comparator.comparingInt(Busy::end));
    private final PriorityQueue<Integer> free = new PriorityQueue<>();
    private int next;

    private record Busy(int end, int layer)
    {}

    public int assign(int tick, int duration)
    {
        while (!this.busy.isEmpty() && this.busy.peek().end() <= tick)
        {
            this.free.add(this.busy.remove().layer());
        }
        int layer = this.free.isEmpty() ? this.next++ : this.free.remove();
        this.busy.add(new Busy(tick + Math.max(1, duration), layer));
        return layer;
    }
}
