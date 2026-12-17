package mchorse.bbs_mod.collab.film;

import java.util.Collections;
import java.util.List;

/**
 * Pure rules about the value paths of collaborative film synchronization. A value of a film is named by a path which
 * starts with the id of the film, and an id may spell like any segment below it: every rule here but {@link #relative}
 * reads a path relative to the film, without that id.
 */
public final class FilmSyncPaths
{
    private static final String REPLAYS = "replays";
    private static final String CAMERA = "camera";
    private static final String KEYFRAMES = "keyframes";
    private static final String PROPERTIES = "properties";

    /** The segments below the film. An empty result is the whole film. */
    public static List<String> relative(List<String> path, String filmId)
    {
        if (path == null)
        {
            return Collections.emptyList();
        }

        return !path.isEmpty() && path.get(0).equals(filmId) ? path.subList(1, path.size()) : path;
    }

    /** Whether the server keeps its copies up to date with this path: everything but the passive work timer */
    public static boolean isServerTracked(List<String> path)
    {
        return path != null && !path.isEmpty() && !"time_spent_active".equals(path.get(path.size() - 1));
    }

    /** A replay, something inside it, or the list itself */
    public static boolean isReplayPath(List<String> relative)
    {
        return relative.size() > 1 && REPLAYS.equals(relative.get(0));
    }

    /** The list of replays or one whole replay */
    public static boolean isReplayStructure(List<String> relative)
    {
        return !relative.isEmpty() && relative.size() <= 2 && REPLAYS.equals(relative.get(0));
    }

    /** Whether the path changes what channels the editor of a replay lists */
    public static boolean changesChannelList(List<String> relative)
    {
        if (relative.size() == 2)
        {
            return true;
        }

        return relative.size() == 3 && ("form".equals(relative.get(2)) || PROPERTIES.equals(relative.get(2)));
    }

    /** One track of the form properties of a replay */
    public static boolean isPropertyChannel(List<String> relative)
    {
        return relative.size() == 4 && REPLAYS.equals(relative.get(0)) && PROPERTIES.equals(relative.get(2));
    }

    /** A change of keyframes alone, which the editors show without being filled again */
    public static boolean isKeyframeOnly(List<String> relative)
    {
        if (relative.isEmpty())
        {
            return false;
        }

        String section = relative.get(0);

        if (REPLAYS.equals(section))
        {
            return relative.size() >= 4 || (relative.size() == 3 && KEYFRAMES.equals(relative.get(2)));
        }

        if (!CAMERA.equals(section) && !"action".equals(section) && !"actions".equals(section))
        {
            return false;
        }

        int channels = relative.indexOf("channels");

        if (channels >= 0 && relative.size() > channels + 1)
        {
            return true;
        }

        for (String segment : relative)
        {
            if (KEYFRAMES.equals(segment) || "channel".equals(segment)
                || "x".equals(segment) || "y".equals(segment) || "z".equals(segment)
                || "yaw".equals(segment) || "pitch".equals(segment) || "roll".equals(segment)
                || "fov".equals(segment) || "distance".equals(segment))
            {
                return true;
            }
        }

        return false;
    }

    /** Whether the path replaces the whole list of camera clips */
    public static boolean isCameraReplacement(List<String> relative)
    {
        return relative.size() == 1 && CAMERA.equals(relative.get(0));
    }

    /** Whether one path is the other or lies inside it, either way around */
    public static boolean overlaps(List<String> a, List<String> b)
    {
        int size = Math.min(a.size(), b.size());

        return a.subList(0, size).equals(b.subList(0, size));
    }

    private FilmSyncPaths()
    {}
}
