package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.data.types.BaseType;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * What the NBT tracks and the data tracks of a replay give a mob form at the tick that is shown: the NBT keys as flat
 * keys with their NBT values, and the entries of the data tracker by the name of their track. It lives only while
 * the form is played (it is not saved) and holds a revision of the NBT part that changes only when a value does, so
 * the renderer reads the NBT of the mob again only then.
 */
public final class MobTrackValues
{
    private final Map<String, BaseType> nbt = new LinkedHashMap<>();
    /** The NBT keys that the tracks say are not there at this tick. */
    private final Set<String> absent = new HashSet<>();
    private final Map<String, Object> data = new HashMap<>();
    private int nbtRevision;
    /** The ticks since the event of each track that holds a world time (see {@link WorldTimeTrack}), by its id. */
    private final Map<String, Long> worldTimes = new HashMap<>();

    /** Sets the value of an NBT key; the revision changes only when the value is another one. */
    public void putNbt(String key, BaseType value)
    {
        BaseType before = this.nbt.put(key, value);
        boolean wasAbsent = this.absent.remove(key);

        if (before == null || !before.equals(value) || wasAbsent)
        {
            this.nbtRevision += 1;
        }
    }

    /** Says that the key is not in the NBT at this tick; the revision changes only when the key was there or not said absent. */
    public void putAbsent(String key)
    {
        boolean was = this.nbt.remove(key) != null;

        if (this.absent.add(key) || was)
        {
            this.nbtRevision += 1;
        }
    }

    /** The track gives nothing for the key: it is neither said present nor absent. */
    public void removeNbt(String key)
    {
        boolean was = this.nbt.remove(key) != null;

        if (this.absent.remove(key) || was)
        {
            this.nbtRevision += 1;
        }
    }

    public void putData(String name, Object value)
    {
        this.data.put(name, value);
    }

    public void removeData(String name)
    {
        this.data.remove(name);
    }

    /** Forgets every value, as when the replay stops giving them. */
    public void clear()
    {
        if (!this.nbt.isEmpty() || !this.absent.isEmpty())
        {
            this.nbt.clear();
            this.absent.clear();
            this.nbtRevision += 1;
        }

        this.data.clear();
        this.worldTimes.clear();
    }

    /** @param elapsed the ticks since the event of the track, or {@code null} when it does not hold a world time */
    public void setWorldTime(String trackId, Long elapsed)
    {
        if (elapsed != null)
        {
            this.worldTimes.put(trackId, elapsed);
        }
        else if (this.worldTimes.remove(trackId) != null)
        {
            /* The recorded value has to be read again in place of the moved one */
            this.nbtRevision += 1;
        }
    }

    public Map<String, Long> worldTimes()
    {
        return Collections.unmodifiableMap(this.worldTimes);
    }

    public Map<String, BaseType> nbt()
    {
        return Collections.unmodifiableMap(this.nbt);
    }

    public Set<String> absent()
    {
        return Collections.unmodifiableSet(this.absent);
    }

    public Map<String, Object> data()
    {
        return Collections.unmodifiableMap(this.data);
    }

    /** A number that changes whenever the NBT values do. */
    public int nbtRevision()
    {
        return this.nbtRevision;
    }
}
