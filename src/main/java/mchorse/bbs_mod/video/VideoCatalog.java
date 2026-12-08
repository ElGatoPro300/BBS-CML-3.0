package mchorse.bbs_mod.video;

import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure domain helpers for categorizing, sorting, and formatting video library entries
 * inside {@code assets/video/}. Zero Minecraft or OpenGL dependencies.
 */
public final class VideoCatalog
{
    public static final String FOLDER_ALL = "";
    public static final String FOLDER_ROOT = "/";
    public static final String ASSETS_VIDEO_PREFIX = "assets:video/";

    public enum Tab
    {
        VIDEOS,
        FAVORITES
    }

    public enum SortMode
    {
        NAME,
        NEWEST,
        SIZE
    }

    public record Entry(
        String id,
        String displayName,
        String folder,
        String extension,
        long sizeBytes,
        long lastModified,
        boolean missing
    )
    {
        public static Entry create(String assetLink, long sizeBytes, long lastModified, boolean missing)
        {
            String display = formatDisplayName(assetLink);
            String folder = extractFolder(display);
            String ext = extractExtension(display);

            return new Entry(assetLink, display, folder, ext, sizeBytes, lastModified, missing);
        }

        public String formatBadge()
        {
            return this.extension.startsWith(".")
                ? this.extension.substring(1).toUpperCase(Locale.ROOT)
                : this.extension.toUpperCase(Locale.ROOT);
        }
    }

    public static boolean isVideoPath(String path)
    {
        return path != null && AudioReader.isVideo(path.toLowerCase(Locale.ROOT));
    }

    public static String formatDisplayName(String assetLink)
    {
        if (assetLink == null)
        {
            return "";
        }

        if (assetLink.startsWith(ASSETS_VIDEO_PREFIX))
        {
            return assetLink.substring(ASSETS_VIDEO_PREFIX.length());
        }

        return assetLink;
    }

    public static String extractFolder(String relativePath)
    {
        if (relativePath == null || relativePath.isEmpty())
        {
            return FOLDER_ROOT;
        }

        int slash = relativePath.indexOf('/');

        return slash > 0 ? relativePath.substring(0, slash) : FOLDER_ROOT;
    }

    public static String extractExtension(String path)
    {
        if (path == null)
        {
            return "";
        }

        int dot = path.lastIndexOf('.');
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));

        if (dot > slash && dot < path.length() - 1)
        {
            return path.substring(dot).toLowerCase(Locale.ROOT);
        }

        return "";
    }

    public static String stripExtension(String path)
    {
        if (path == null)
        {
            return "";
        }

        String ext = extractExtension(path);

        return ext.isEmpty() ? path : path.substring(0, path.length() - ext.length());
    }

    /**
     * Count entries per top-level subfolder inside {@code assets/video/}.
     * Returns an empty map when all videos live flat in the root folder.
     */
    public static Map<String, Integer> countFolders(Collection<Entry> entries)
    {
        Map<String, Integer> unsorted = new LinkedHashMap<>();
        boolean hasSubfolder = false;

        if (entries != null)
        {
            for (Entry entry : entries)
            {
                String folder = entry.folder();

                if (!FOLDER_ROOT.equals(folder))
                {
                    hasSubfolder = true;
                }

                unsorted.put(folder, unsorted.getOrDefault(folder, 0) + 1);
            }
        }

        if (!hasSubfolder)
        {
            return Map.of();
        }

        List<String> keys = new ArrayList<>(unsorted.keySet());

        keys.sort((a, b) ->
        {
            if (FOLDER_ROOT.equals(a)) return -1;
            if (FOLDER_ROOT.equals(b)) return 1;

            return NaturalOrderComparator.compare(true, a, b);
        });

        Map<String, Integer> sorted = new LinkedHashMap<>();

        for (String key : keys)
        {
            sorted.put(key, unsorted.get(key));
        }

        return sorted;
    }

    public static List<Entry> filterByFolder(Collection<Entry> entries, String folder)
    {
        List<Entry> result = new ArrayList<>();

        if (entries == null)
        {
            return result;
        }

        boolean all = folder == null || folder.isEmpty();

        for (Entry entry : entries)
        {
            if (all || folder.equals(entry.folder()))
            {
                result.add(entry);
            }
        }

        return result;
    }

    public static void sortEntries(List<Entry> entries, SortMode mode)
    {
        if (entries == null || entries.size() <= 1)
        {
            return;
        }

        SortMode resolved = mode == null ? SortMode.NAME : mode;

        if (resolved == SortMode.NEWEST)
        {
            entries.sort((a, b) ->
            {
                int cmp = Long.compare(b.lastModified(), a.lastModified());

                return cmp != 0 ? cmp : NaturalOrderComparator.compare(true, a.displayName(), b.displayName());
            });
        }
        else if (resolved == SortMode.SIZE)
        {
            entries.sort((a, b) ->
            {
                int cmp = Long.compare(b.sizeBytes(), a.sizeBytes());

                return cmp != 0 ? cmp : NaturalOrderComparator.compare(true, a.displayName(), b.displayName());
            });
        }
        else
        {
            entries.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));
        }
    }

    public static String formatDuration(float seconds)
    {
        if (seconds < 0F || Float.isNaN(seconds) || Float.isInfinite(seconds))
        {
            return "0:00";
        }

        int totalSeconds = (int) Math.floor(seconds);
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        int secs = totalSeconds % 60;

        if (hours > 0)
        {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs);
        }

        return String.format(Locale.ROOT, "%d:%02d", minutes, secs);
    }

    public static String formatFileSize(long bytes)
    {
        if (bytes <= 0L)
        {
            return "0 B";
        }

        if (bytes < 1024L)
        {
            return bytes + " B";
        }

        double kb = bytes / 1024D;

        if (kb < 1024D)
        {
            return String.format(Locale.ROOT, "%.1f KB", kb);
        }

        double mb = kb / 1024D;

        if (mb < 1024D)
        {
            return String.format(Locale.ROOT, "%.1f MB", mb);
        }

        return String.format(Locale.ROOT, "%.2f GB", mb / 1024D);
    }

    private VideoCatalog()
    {}
}
