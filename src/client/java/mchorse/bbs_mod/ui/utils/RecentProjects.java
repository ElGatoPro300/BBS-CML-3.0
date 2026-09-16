package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.ContentType;

import java.util.ArrayList;
import java.util.List;

/**
 * The trail of projects most recently opened, newest first.
 *
 * <p>Kept in the settings as one string of {@code type:id} entries so it survives a
 * restart without needing a file of its own. Short enough that parsing it when a menu
 * opens costs nothing, and it is only written when the trail actually changes.</p>
 */
public class RecentProjects
{
    private static final int MAX = 10;
    private static final String SEPARATOR = ",";
    private static final String FIELD = ":";

    /** One remembered project: which repository it lives in, and its id there. */
    public record Entry(ContentType type, String id)
    {}

    /**
     * Push a project to the front of the trail, dropping any earlier visit to it so a
     * project appears once, at its most recent position.
     */
    public static void add(ContentType type, String id)
    {
        if (type == null || id == null || id.isEmpty())
        {
            return;
        }

        String entry = key(type, id);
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
    public static void remove(ContentType type, String id)
    {
        if (type == null || id == null)
        {
            return;
        }

        String entry = key(type, id);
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
    public static void rename(ContentType type, String from, String to)
    {
        if (type == null || from == null || to == null)
        {
            return;
        }

        String entry = key(type, from);
        String renamed = key(type, to);
        List<String> kept = new ArrayList<>();

        for (String other : split())
        {
            kept.add(other.equals(entry) ? renamed : other);
        }

        set(kept);
    }

    /** Forget everything filed under a folder, for when the folder itself goes. */
    public static void removeFolder(ContentType type, String path)
    {
        if (type == null || path == null || path.isEmpty())
        {
            return;
        }

        String prefix = key(type, folder(path));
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
    public static void renameFolder(ContentType type, String from, String to)
    {
        if (type == null || from == null || to == null || from.isEmpty())
        {
            return;
        }

        String prefix = key(type, folder(from));
        String renamed = key(type, folder(to));
        List<String> kept = new ArrayList<>();

        for (String other : split())
        {
            kept.add(other.startsWith(prefix)
                ? renamed + other.substring(prefix.length())
                : other);
        }

        set(kept);
    }

    private static String folder(String path)
    {
        return path.endsWith("/") ? path : path + "/";
    }

    private static String key(ContentType type, String id)
    {
        return type.getId() + FIELD + id;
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

    /** The trail, newest first, with anything whose content type has gone dropped. */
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

            ContentType type = ContentType.getType(entry.substring(0, field));

            if (type != null)
            {
                entries.add(new Entry(type, entry.substring(field + 1)));
            }
        }

        return entries;
    }

    private static String[] split()
    {
        String value = BBSSettings.recentProjects.get();

        return value == null || value.isEmpty() ? new String[0] : value.split(SEPARATOR);
    }
}
