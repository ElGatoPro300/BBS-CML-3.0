package mchorse.bbs_mod.rendering.soft;

import java.util.ArrayList;
import java.util.List;

/**
 * The soft draws of one frame, as plain data: entries go in as they are
 * submitted and come out once, in back-to-front order. The payload is whatever
 * the adapter needs to replay a draw. Pure Java, so the ordering is testable
 * without a renderer.
 */
public final class SoftBatch<T>
{
    private final List<Entry<T>> entries = new ArrayList<>();
    private int counter;

    public void add(SoftDrawSpec spec, T payload)
    {
        this.entries.add(new Entry<>(spec, payload, this.counter++));
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }

    public int size()
    {
        return this.entries.size();
    }

    public void clear()
    {
        this.entries.clear();
    }

    /**
     * Removes every entry and returns them back to front. Entries with equal
     * keys keep their submit order, so the result is stable frame to frame.
     */
    public List<Entry<T>> drain()
    {
        List<Entry<T>> sorted = new ArrayList<>(this.entries);

        this.entries.clear();
        sorted.sort((a, b) ->
        {
            int result = SoftSortOrder.comparator().compare(a.spec().key(), b.spec().key());

            return result != 0 ? result : Integer.compare(a.order(), b.order());
        });

        return sorted;
    }

    /**
     * @param spec    how the draw is ordered and replayed
     * @param payload what the adapter replays
     * @param order   submit order, the last tie-break
     */
    public record Entry<T>(SoftDrawSpec spec, T payload, int order)
    {}
}
