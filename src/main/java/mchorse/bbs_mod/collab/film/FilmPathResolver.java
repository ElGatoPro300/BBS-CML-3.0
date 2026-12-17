package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.api.values.ValueEditRequest;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Collections;
import java.util.List;

/**
 * Pure domain path resolution, validation, and targeted application utilities for collaborative
 * film synchronization and undo path lookup.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmPathResolver
{
    public static BaseValue resolveValue(ValueGroup root, DataPath path)
    {
        return path == null ? null : resolveValue(root, path.strings);
    }

    public static BaseValue resolveValue(ValueGroup root, List<String> path)
    {
        if (root == null || path == null)
        {
            return null;
        }

        if (path.isEmpty())
        {
            return root;
        }

        int start = 0;
        List<String> prefix = root.getPathSegments();

        if (!prefix.isEmpty() && path.size() >= prefix.size() && path.subList(0, prefix.size()).equals(prefix))
        {
            start = prefix.size();
        }
        else if (path.get(0).equals(root.getId()))
        {
            start = 1;
        }

        return walk(root, path.subList(start, path.size()));
    }

    public static boolean isIgnoredEditPath(BaseValue value)
    {
        if (value == null)
        {
            return true;
        }

        return "time_spent_active".equals(value.getId());
    }

    public static boolean applyAtPath(Film film, List<String> path, BaseType data, ValueEditRequest.Origin origin)
    {
        if (film == null || path == null || data == null)
        {
            return false;
        }

        List<String> relative = FilmSyncPaths.relative(path, film.getId());

        /* The whole film is never replaced from a single value */
        if (relative.isEmpty())
        {
            return false;
        }

        BaseValue current = walk(film, relative);

        if (current == null)
        {
            current = createPropertyChannel(film, relative, data);
        }

        if (current == null)
        {
            return false;
        }

        film.preNotify(IValueListener.FLAG_UNMERGEABLE);

        if (origin != null)
        {
            current.applyEditData(data, origin);
        }
        else
        {
            current.fromData(data);
        }

        film.postNotify(IValueListener.FLAG_UNMERGEABLE);

        return true;
    }

    /** Applies a live edit to a copy that the server holds, where an edit of the whole film replaces the copy */
    static void applyToServerCopy(Film film, List<String> path, BaseType data)
    {
        if (FilmSyncPaths.relative(path, film.getId()).isEmpty())
        {
            film.fromData(data);

            return;
        }

        applyAtPath(film, path, data, null);
    }

    public static boolean wouldClearLocalCamera(Film film, MapType data)
    {
        if (data == null)
        {
            return false;
        }

        BaseType camera = data.get("camera");

        return camera != null && camera.isList() && wouldClearLocalCamera(film, camera);
    }

    public static boolean wouldClearLocalCamera(Film film, BaseType data)
    {
        return film != null
            && data != null
            && data.isList()
            && clipCount(film.camera) > 0
            && data.asList().size() == 0;
    }

    public static int clipCount(Clips clips)
    {
        return clips == null || clips.get() == null ? 0 : clips.get().size();
    }

    public static List<String> nonEmptyPath(List<String> path)
    {
        return path == null ? Collections.emptyList() : path;
    }

    private static BaseValue walk(BaseValue root, List<String> segments)
    {
        BaseValue current = root;

        for (String segment : segments)
        {
            if (!(current instanceof BaseValueGroup group))
            {
                return null;
            }

            current = group.get(segment);
        }

        return current;
    }

    /** The first keyframe of a form property makes its channel, which the other copies of the film don't have yet */
    private static BaseValue createPropertyChannel(Film film, List<String> relative, BaseType data)
    {
        if (!FilmSyncPaths.isPropertyChannel(relative) || !data.isMap()
            || !(walk(film.replays, relative.subList(1, 2)) instanceof Replay replay))
        {
            return null;
        }

        IKeyframeFactory factory = KeyframeFactories.FACTORIES.get(data.asMap().getString("type"));

        return factory == null ? null : replay.properties.registerChannel(relative.get(3), factory);
    }

    private FilmPathResolver()
    {}
}
