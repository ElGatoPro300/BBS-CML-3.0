package mchorse.bbs_mod.projects;

import mchorse.bbs_mod.BBSSettings;

import java.util.ArrayList;
import java.util.List;

/**
 * The trail of projects most recently opened, newest first.
 *
 * <p>Domain API: content-type id + asset id only. Persistence is one settings string of
 * {@code typeId:assetId} entries so the trail survives a restart. Client adapters resolve
 * {@code typeId} to UI panels; this class must not import dashboard or Minecraft types.</p>
 *
 * <p>Replaces the former client-only {@code mchorse.bbs_mod.ui.utils.RecentProjects}
 * (removed in Wave 4). When porting features from BBS CML 2.2 that still call
 * {@code RecentProjects}, map them here and pass {@code ContentType.getId()} at the
 * UI boundary.</p>
 */
public final class ProjectTrail
{
    private static final int MAX = 10;
    private static final String SEPARATOR = ",";
    private static final String FIELD = ":";

    /** One remembered project: repository kind id, and its asset id there. */
    public record Entry(String typeId, String id)
    {}

    private ProjectTrail()
    {}

    /**
     * Push a project to the front of the trail, dropping any earlier visit to it so a
     * project appears once, at its most recent position.
     */
    public static void add(String typeId, String id)
    {
        if (typeId == null || typeId.isEmpty() || id == null || id.isEmpty())
        {
            return;
        }

        String entry = key(typeId, id);
        List<String> kept = new ArrayList<>();

        kept.add(entry);

        for (String other : split())
        {
            if (!other.equals(entry) && kept.size() < MAX)
            {
                kept.add(other);
            }
        }

        set(kept);
    }

    /** Forget a project. The project itself stays exactly where it is. */
    public static void remove(String typeId, String id)
    {
        if (typeId == null || id == null)
        {
            return;
        }

        String entry = key(typeId, id);
        List<String> kept = new ArrayList<>();

        for (String other : split())
        {
            if (!other.equals(entry))
            {
                kept.add(other);
            }
        }

        set(kept);
    }

    /**
     * Follow a project that has been renamed, keeping its place in the trail: it is the
     * same project, and dropping it would lose a visit that did happen.
     */
    public static void rename(String typeId, String from, String to)
    {
        if (typeId == null || from == null || to == null)
        {
            return;
        }

        String entry = key(typeId, from);
        String renamed = key(typeId, to);
        List<String> kept = new ArrayList<>();

        for (String other : split())
        {
            kept.add(other.equals(entry) ? renamed : other);
        }

        set(kept);
    }

    /** Forget everything filed under a folder, for when the folder itself goes. */
    public static void removeFolder(String typeId, String path)
    {
        if (typeId == null || path == null || path.isEmpty())
        {
            return;
        }

        String prefix = key(typeId, folder(path));
        List<String> kept = new ArrayList<>();

        for (String other : split())
        {
            if (!other.startsWith(prefix))
            {
                kept.add(other);
            }
        }

        set(kept);
    }

    /** Follow a renamed folder, for everything the trail holds from inside it. */
    public static void renameFolder(String typeId, String from, String to)
    {
        if (typeId == null || from == null || to == null || from.isEmpty())
        {
            return;
        }

        String prefix = key(typeId, folder(from));
        String renamed = key(typeId, folder(to));
        List<String> kept = new ArrayList<>();

        for (String other : split())
        {
            kept.add(other.startsWith(prefix)
                ? renamed + other.substring(prefix.length())
                : other);
        }

        set(kept);
    }

    /** The trail, newest first. Callers that need a live content type resolve {@link Entry#typeId()}. */
    public static List<Entry> get()
    {
        List<Entry> entries = new ArrayList<>();

        for (String entry : split())
        {
            int field = entry.indexOf(FIELD);

            if (field <= 0 || field >= entry.length() - 1)
            {
                continue;
            }

            entries.add(new Entry(entry.substring(0, field), entry.substring(field + 1)));
        }

        return entries;
    }

    private static String folder(String path)
    {
        return path.endsWith("/") ? path : path + "/";
    }

    private static String key(String typeId, String id)
    {
        return typeId + FIELD + id;
    }

    private static void set(List<String> entries)
    {
        String value = String.join(SEPARATOR, entries);

        /* Opening the same project twice in a row changes nothing, and this runs on
         * every tab switch, so do not wake the settings writer for it */
        if (!value.equals(BBSSettings.recentProjects.get()))
        {
            BBSSettings.recentProjects.set(value);
        }
    }

    private static String[] split()
    {
        String value = BBSSettings.recentProjects.get();

        return value == null || value.isEmpty() ? new String[0] : value.split(SEPARATOR);
    }
}
