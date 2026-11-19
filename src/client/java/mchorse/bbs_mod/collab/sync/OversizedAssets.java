package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.ui.UIKeys;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks relative asset paths whose server size exceeded the configured sync limit.
 */
public final class OversizedAssets
{
    private static final Set<String> KNOWN_ROOTS = Set.of("models/", "textures/", "audio/", "sounds/", "video/", "particles/");
    private static final ConcurrentHashMap<String, Long> OVERSIZED = new ConcurrentHashMap<>();

    private OversizedAssets()
    {}

    public static void clear()
    {
        OVERSIZED.clear();
    }

    public static void mark(String relativePath, long bytes)
    {
        String key = normalize(relativePath);

        if (key != null && !key.isEmpty())
        {
            OVERSIZED.put(key, bytes);
        }
    }

    public static void unmark(String relativePath)
    {
        String key = normalize(relativePath);

        if (key != null)
        {
            OVERSIZED.remove(key);
        }
    }

    public static boolean isEmpty()
    {
        return OVERSIZED.isEmpty();
    }

    public static Map<String, Long> snapshot()
    {
        return Collections.unmodifiableMap(OVERSIZED);
    }

    public static Long sizeOf(String linkOrPath)
    {
        if (OVERSIZED.isEmpty() || linkOrPath == null || linkOrPath.isEmpty())
        {
            return null;
        }

        String key = normalize(linkOrPath);

        if (key == null)
        {
            return null;
        }

        Long exact = OVERSIZED.get(key);

        if (exact != null)
        {
            return exact;
        }

        for (String root : KNOWN_ROOTS)
        {
            Long byRoot = OVERSIZED.get(root + key);

            if (byRoot != null)
            {
                return byRoot;
            }
        }

        return null;
    }

    public static String label(long bytes)
    {
        if (bytes <= 0L)
        {
            return UIKeys.COLLAB_ASSETS_FILE_TOO_LARGE.get();
        }

        return UIKeys.COLLAB_ASSETS_FILE_TOO_LARGE.get() + " (" + formatSize(bytes) + ")";
    }

    public static String formatSize(long bytes)
    {
        if (bytes >= 1024L * 1024L * 1024L)
        {
            return String.format(Locale.ROOT, "%.1f GB", bytes / (double) (1024L * 1024L * 1024L));
        }

        return Math.max(1L, Math.round(bytes / (double) (1024L * 1024L))) + " MB";
    }

    private static String normalize(String raw)
    {
        if (raw == null)
        {
            return null;
        }

        String normalized = raw.replace('\\', '/').trim();

        if (normalized.startsWith("assets:"))
        {
            normalized = normalized.substring("assets:".length());
        }

        while (normalized.startsWith("/"))
        {
            normalized = normalized.substring(1);
        }

        return normalized;
    }
}
