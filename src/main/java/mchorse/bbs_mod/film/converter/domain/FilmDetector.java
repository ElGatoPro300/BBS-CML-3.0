package mchorse.bbs_mod.film.converter.domain;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

public final class FilmDetector
{
    public enum Kind { LEGACY, AMBIGUOUS, MODERN, INVALID }

    private FilmDetector()
    {}

    public static Kind detect(MapType map)
    {
        if (!(map.get("camera") instanceof ListType) || !(map.get("replays") instanceof ListType))
        {
            return Kind.INVALID;
        }
        /* Reject FS and BBS 2 formats explicitly so they are never misclassified as CML 2. */
        if (map.has("bbs_format") || map.has("bbs_version"))
        {
            return Kind.INVALID;
        }
        if (map.has("schema_version"))
        {
            return map.getInt("schema_version") == 2 ? Kind.LEGACY : Kind.INVALID;
        }
        for (BaseType data : map.getList("replays"))
        {
            if (!(data instanceof MapType replay)) continue;
            if (replay.has("props") || replay.has("animation") || replay.has("layers")) return Kind.INVALID;
            if (replay.getMap("properties").has("tracks") || replay.getString("id").matches("[0-9a-f]{8}")) return Kind.INVALID;
        }
        for (BaseType data : map.getList("camera"))
        {
            if (!(data instanceof MapType clip)) continue;
            String type = clip.getString("type");
            if (type.equals("bbs:movement") || type.equals("movement")) return Kind.INVALID;
            if ((type.equals("bbs:subtitle") || type.equals("bbs:image") || type.equals("bbs:video"))
                && clip.has("placement")) return Kind.INVALID;
        }
        if (map.has("screen") || map.has("projectData") || map.has("totalTimeWorked"))
        {
            return Kind.LEGACY;
        }
        if (map.has("created_at") || map.has("time_spent_active") || map.has("replay_categories"))
        {
            return Kind.MODERN;
        }
        return Kind.AMBIGUOUS;
    }
}
