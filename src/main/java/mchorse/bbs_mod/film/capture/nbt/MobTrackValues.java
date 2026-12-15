package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.data.types.BaseType;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the NBT tracks and the data tracks of a replay give a mob form at the tick that is shown: the NBT keys as flat
 * keys with their NBT values, and the entries of the data tracker by the name of their track. It lives only while
 * the form is played (it is not saved) and holds a revision of the NBT part that changes only when a value does, so
 * the renderer reads the NBT of the mob again only then.
 */
public final class MobTrackValues
{
    private final Map<String, BaseType> nbt = new LinkedHashMap<>();
    private final Map<String, Object> data = new HashMap<>();
    private int nbtRevision;

    /** Sets the value of an NBT key; the revision changes only when the value is another one. */
    public void putNbt(String key, BaseType value)
    {
        BaseType before = this.nbt.put(key, value);

        if (before == null || !before.equals(value))
        {
            this.nbtRevision += 1;
        }
    }

    public void removeNbt(String key)
    {
        if (this.nbt.remove(key) != null)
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
        if (!this.nbt.isEmpty())
        {
            this.nbt.clear();
            this.nbtRevision += 1;
        }

        this.data.clear();
    }

    public Map<String, BaseType> nbt()
    {
        return Collections.unmodifiableMap(this.nbt);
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
