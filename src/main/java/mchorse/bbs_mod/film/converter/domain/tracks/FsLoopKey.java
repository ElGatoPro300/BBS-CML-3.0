package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.MapType;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A keyframe of a channel whose loops are being written out. What 3.0 cannot say about it goes in fields of its own, which
 * {@link FsKeyframeBaker} reads and takes out; the values can be converted between the two.
 */
public final class FsLoopKey
{
    /** The tick to save it at, when another keyframe already is where it belongs. */
    public static final String OUT = "fs_tick";
    /** It comes after the end of its loop: the tick where the way to it stops. */
    public static final String CUT = "fs_cut";
    /** How many ticks after the first pass its pass is: the steps of a pass are the ones of the first. */
    public static final String LATE = "fs_late";
    /** It keeps its value until the next one. */
    public static final String HOLD = "fs_hold";
    /** Its tick still belongs to what comes before it. */
    public static final String CLOSED = "fs_closed";
    /** It is only there for a curve that looks at it. */
    public static final String GHOST = "fs_ghost";
    /** How far away in the list is the keyframe before its segment, when it is not the previous one. */
    public static final String PRE = "fs_pre";
    /** The same for the one after its segment. */
    public static final String POST = "fs_post";

    public final MapType key;
    public FsLoopKey pre;
    public FsLoopKey post;

    public FsLoopKey(MapType key)
    {
        this.key = key;
    }

    /** Writes in every keyframe where its neighbours are. */
    public static void link(List<FsLoopKey> keys)
    {
        Map<FsLoopKey, Integer> positions = new IdentityHashMap<>();

        for (int i = 0; i < keys.size(); i++)
        {
            positions.put(keys.get(i), i);
        }

        for (int i = 0; i < keys.size(); i++)
        {
            FsLoopKey key = keys.get(i);

            offset(key.key, PRE, positions.get(key.pre), i, step(keys, i, -1));
            offset(key.key, POST, positions.get(key.post), i, step(keys, step(keys, i, 1), 1));
        }
    }

    private static void offset(MapType key, String field, Integer position, int index, int usual)
    {
        if (position != null && position != usual)
        {
            key.putInt(field, position - index);
        }
    }

    /** The next keyframe that is not a ghost, or the same one at the ends. */
    private static int step(List<FsLoopKey> keys, int index, int direction)
    {
        for (int i = index + direction; i >= 0 && i < keys.size(); i += direction)
        {
            if (!keys.get(i).key.has(GHOST))
            {
                return i;
            }
        }

        return index;
    }

    public float tick()
    {
        return this.key.getFloat("tick");
    }

    /** Takes a keyframe to another pass of its loop. */
    public FsLoopKey later(float offset)
    {
        FsLoopKey copy = this.at(this.tick() + offset);

        copy.key.putFloat(LATE, offset);

        return copy;
    }

    /** The same keyframe at another tick. */
    public FsLoopKey at(float tick)
    {
        FsLoopKey copy = new FsLoopKey(this.key.copy().asMap());

        for (String field : new String[] {OUT, CUT, LATE, HOLD, CLOSED, GHOST, PRE, POST})
        {
            copy.key.remove(field);
        }

        copy.key.putFloat("tick", tick);

        return copy;
    }

    public FsLoopKey out(float tick)
    {
        this.key.putFloat(OUT, tick);

        return this;
    }

    public FsLoopKey flag(String flag)
    {
        this.key.putBool(flag, true);

        return this;
    }
}
