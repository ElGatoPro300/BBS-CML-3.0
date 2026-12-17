package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.WorldTimeTrack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Keeps the world times of a mob form in step with the film (see {@link WorldTimeTrack}): the entity is told the world
 * time that is as long ago as the event is in the film.
 */
public final class MobWorldTimeClock
{
    /** The world time the entity was last told for each track. */
    private final Map<String, Long> told = new HashMap<>();

    public void reset()
    {
        this.told.clear();
    }

    /**
     * Whether the entity has to read its NBT again: the film moved apart from the world (a pause, a jump).
     *
     * @param elapsed the ticks since the event of each marked track, by the id of the track
     */
    public boolean drifted(Map<String, Long> elapsed, long worldTime)
    {
        for (Map.Entry<String, Long> entry : elapsed.entrySet())
        {
            if (NbtTrackId.isTrack(entry.getKey()) && this.isApart(entry.getKey(), entry.getValue(), worldTime))
            {
                return true;
            }
        }

        return false;
    }

    /** The NBT values of the tracks with the world times of the marked ones moved to the present. */
    public Map<String, BaseType> nbt(Map<String, BaseType> values, Map<String, Long> elapsed, long worldTime)
    {
        Map<String, BaseType> moved = new LinkedHashMap<>(values);

        for (Map.Entry<String, Long> entry : elapsed.entrySet())
        {
            if (!NbtTrackId.isTrack(entry.getKey()))
            {
                continue;
            }

            String key = NbtTrackId.flatKey(entry.getKey());
            BaseType value = moved.get(key);
            long recorded = value instanceof NumericType number ? number.longValue() : 0L;
            long time = this.time(entry.getKey(), recorded, entry.getValue(), worldTime);

            if (value instanceof LongType)
            {
                moved.put(key, new LongType(time));
            }
            else if (value instanceof IntType)
            {
                moved.put(key, new IntType((int) time));
            }
        }

        return moved;
    }

    /** The value of an entry of the data tracker, moved to the present when its track is marked. */
    public Object data(String name, Object value, Map<String, Long> elapsed, long worldTime)
    {
        String id = NbtTrackId.ofData(name);
        Long ago = elapsed.get(id);

        if (ago == null)
        {
            return value;
        }

        if (value instanceof Long number)
        {
            return this.time(id, number, ago, worldTime);
        }

        return value instanceof Integer number ? (Object) (int) this.time(id, number, ago, worldTime) : value;
    }

    /** The time to tell for a recorded one: zero says it never happened, and the sign is part of what it says. */
    private long time(String id, long recorded, long elapsed, long worldTime)
    {
        if (this.isApart(id, elapsed, worldTime))
        {
            this.told.put(id, Math.max(1L, worldTime - elapsed));
        }

        long time = this.told.get(id);

        return recorded == 0L ? 0L : recorded < 0L ? -time : time;
    }

    private boolean isApart(String id, long elapsed, long worldTime)
    {
        Long time = this.told.get(id);

        if (time == null)
        {
            return true;
        }

        long age = worldTime - time;

        return elapsed >= WorldTimeTrack.SETTLED ? age < WorldTimeTrack.SETTLED : Math.abs(age - elapsed) > 1L;
    }
}
