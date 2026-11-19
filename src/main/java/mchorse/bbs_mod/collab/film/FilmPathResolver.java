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

        BaseValue current = root;

        for (int i = start; i < path.size(); i++)
        {
            if (!(current instanceof BaseValueGroup group))
            {
                return null;
            }

            current = group.get(path.get(i));

            if (current == null)
            {
                return null;
            }
        }

        return current;
    }

    /**
     * Resolves a sync path on a {@link Film}, falling back to explicit replay keyframe/property
     * lookups when intermediate segments bypass standard group indexing.
     */
    public static BaseValue resolveSyncTarget(Film film, List<String> path)
    {
        if (film == null || path == null || path.isEmpty())
        {
            return null;
        }

        BaseValue generic = resolveValue(film, path);

        if (generic != null)
        {
            return generic;
        }

        if (!"replays".equals(path.get(0)) || path.size() < 4)
        {
            return null;
        }

        try
        {
            int replayIndex = Integer.parseInt(path.get(1));
            List<Replay> replays = film.replays.getList();

            if (replayIndex < 0 || replayIndex >= replays.size())
            {
                return null;
            }

            Replay replay = replays.get(replayIndex);
            String group = path.get(2);
            String channelId = path.get(3);

            if ("keyframes".equals(group))
            {
                return replay.keyframes.get(channelId);
            }

            if ("properties".equals(group))
            {
                return replay.properties.properties.get(channelId);
            }
        }
        catch (Exception ignored)
        {
            return null;
        }

        return null;
    }

    public static boolean isServerTracked(List<String> path)
    {
        if (path == null || path.isEmpty())
        {
            return false;
        }

        if ("time_spent_active".equals(path.get(path.size() - 1)))
        {
            return false;
        }

        if ("replays".equals(path.get(0)))
        {
            return path.size() == 1 || path.size() >= 2;
        }

        return false;
    }

    public static boolean isIgnoredEditPath(BaseValue value)
    {
        if (value == null)
        {
            return true;
        }

        return "time_spent_active".equals(value.getId());
    }

    public static boolean isReplayPath(DataPath path)
    {
        return path != null && !path.strings.isEmpty() && "replays".equals(path.strings.get(0));
    }

    public static boolean applyAtPath(Film film, List<String> path, BaseType data, ValueEditRequest.Origin origin)
    {
        if (film == null || path == null || data == null)
        {
            return false;
        }

        BaseValue current = film;

        for (String segment : path)
        {
            if (segment.equals(film.getId()))
            {
                continue;
            }

            if (!(current instanceof BaseValueGroup group))
            {
                return false;
            }

            current = group.get(segment);

            if (current == null)
            {
                return false;
            }
        }

        if (current == film)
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

    public static int syncSectionIndex(List<String> path)
    {
        if (path == null || path.isEmpty())
        {
            return -1;
        }

        String head = path.get(0);

        if ("camera".equals(head) || "action".equals(head) || "actions".equals(head) || "replays".equals(head))
        {
            return 0;
        }

        if (path.size() > 1)
        {
            String second = path.get(1);

            if ("camera".equals(second) || "action".equals(second) || "actions".equals(second) || "replays".equals(second))
            {
                return 1;
            }
        }

        return -1;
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

    public static boolean wouldClearLocalCamera(Film film, List<String> path, BaseType data)
    {
        if (path == null)
        {
            return false;
        }

        boolean replacement = path.size() == 1
            ? "camera".equals(path.get(0))
            : path.size() == 2 && "camera".equals(path.get(1));

        return replacement && wouldClearLocalCamera(film, data);
    }

    public static boolean wouldClearLocalCamera(Film film, BaseType data)
    {
        return film != null
            && data != null
            && data.isList()
            && clipCount(film.camera) > 0
            && data.asList().size() == 0;
    }

    public static boolean isClipKeyframeOnlyPath(List<String> path)
    {
        if (path == null || path.isEmpty())
        {
            return false;
        }

        int channelsIndex = path.indexOf("channels");

        if (channelsIndex >= 0 && path.size() > channelsIndex + 1)
        {
            return true;
        }

        for (String segment : path)
        {
            if ("keyframes".equals(segment) || "channel".equals(segment)
                || "x".equals(segment) || "y".equals(segment) || "z".equals(segment)
                || "yaw".equals(segment) || "pitch".equals(segment) || "roll".equals(segment)
                || "fov".equals(segment) || "distance".equals(segment))
            {
                return true;
            }
        }

        return false;
    }

    public static int clipCount(Clips clips)
    {
        return clips == null || clips.get() == null ? 0 : clips.get().size();
    }

    public static List<String> nonEmptyPath(List<String> path)
    {
        return path == null ? Collections.emptyList() : path;
    }

    private FilmPathResolver()
    {}
}
