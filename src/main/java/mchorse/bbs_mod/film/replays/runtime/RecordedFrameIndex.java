package mchorse.bbs_mod.film.replays.runtime;

import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Floor sampling supports seeks without dispatching irreversible events. */
public final class RecordedFrameIndex<T>
{
    private final Map<String, NavigableMap<Integer, T>> frames = new HashMap<>();

    public void add(String identity, int tick, T value)
    {
        this.frames.computeIfAbsent(identity, key -> new TreeMap<>()).put(tick, value);
    }

    public Map<String, T> sample(int tick)
    {
        Map<String, T> result = new HashMap<>();
        for (Map.Entry<String, NavigableMap<Integer, T>> entry : this.frames.entrySet())
        {
            Map.Entry<Integer, T> frame = entry.getValue().floorEntry(tick);
            if (frame != null)
            {
                result.put(entry.getKey(), frame.getValue());
            }
        }
        return result;
    }

    public void clear()
    {
        this.frames.clear();
    }

    public boolean isEmpty()
    {
        return this.frames.isEmpty();
    }
}
