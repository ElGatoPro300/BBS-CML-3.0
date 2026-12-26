package mchorse.bbs_mod.film.converter.domain;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.fs.FsReferences;

public final class FilmDetector
{
    public enum Kind { LEGACY, AMBIGUOUS, FS, MODERN, INVALID }

    private FilmDetector()
    {}

    public static Kind detect(MapType map)
    {
        if (!(map.get("camera") instanceof ListType) || !(map.get("replays") instanceof ListType))
        {
            return Kind.INVALID;
        }
        /* Reject the BBS 2 format explicitly so it is never misclassified as CML 2. */
        if (map.has("bbs_format"))
        {
            return Kind.INVALID;
        }
        if (map.has("schema_version"))
        {
            return map.getInt("schema_version") == 2 ? Kind.LEGACY : Kind.INVALID;
        }
        boolean fs = map.has("bbs_version");
        for (BaseType data : map.getList("replays"))
        {
            if (!(data instanceof MapType replay)) continue;
            if (replay.has("props") || replay.has("animation") || replay.has("layers")) return Kind.INVALID;
            fs |= replay.getMap("properties").get("tracks") instanceof ListType || FsReferences.isId(replay.getString("id"));
        }
        for (BaseType data : map.getList("camera"))
        {
            if (!(data instanceof MapType clip)) continue;
            String type = clip.getString("type");
            if (type.equals("bbs:movement") || type.equals("movement")) return Kind.INVALID;
            fs |= (type.equals("bbs:subtitle") || type.equals("bbs:image") || type.equals("bbs:video")) && clip.has("placement");
        }
        if (fs)
        {
            return Kind.FS;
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
