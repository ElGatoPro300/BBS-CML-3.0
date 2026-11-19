package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Applies only POV fields changed since the sender's baseline, retaining unrelated peer edits. */
public final class CollabPovMerge
{
    public static final String BASE_KEY = "collab_pov_base";

    private CollabPovMerge()
    {}

    public static MapType filmBaseline(MapType film)
    {
        MapType result = new MapType();

        if (film != null)
        {
            int index = 0;

            for (BaseType replay : film.getList("replays"))
            {
                if (replay instanceof MapType data && data.get("pov") instanceof MapType pov)
                {
                    result.put(String.valueOf(index), pov.copy());
                }

                index++;
            }
        }

        return result;
    }

    public static void apply(ReplayPov target, MapType incoming, BaseType baseline)
    {
        target.fromData(merge(target.toData(), incoming, baseline));
    }

    private static BaseType merge(BaseType current, BaseType incoming, BaseType baseline)
    {
        if (Objects.equals(incoming, baseline))
        {
            return current == null ? null : current.copy();
        }

        if (incoming instanceof MapType next && baseline instanceof MapType previous && current instanceof MapType present)
        {
            MapType result = present.copy().asMap();
            Set<String> keys = new HashSet<>(next.elements.keySet());
            keys.addAll(previous.elements.keySet());

            for (String key : keys)
            {
                BaseType value = merge(present.get(key), next.get(key), previous.get(key));

                if (value == null)
                {
                    result.remove(key);
                }
                else
                {
                    result.put(key, value);
                }
            }

            return result;
        }

        return incoming == null ? null : incoming.copy();
    }
}
