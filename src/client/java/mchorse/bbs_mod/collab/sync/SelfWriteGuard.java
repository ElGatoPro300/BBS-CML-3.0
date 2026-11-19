package mchorse.bbs_mod.collab.sync;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers recently downloaded or stubbed files so {@link AssetAutoSyncWatcher}
 * does not mistake our own disk writes for local artist edits.
 */
public final class SelfWriteGuard
{
    private static final long TTL_MS = 10_000L;
    private static final int SWEEP_THRESHOLD = 128;
    private static final Map<String, Long> RECENT = new ConcurrentHashMap<>();

    private SelfWriteGuard()
    {}

    public static void record(Path path)
    {
        if (path == null)
        {
            return;
        }

        long now = System.currentTimeMillis();

        RECENT.put(path.toAbsolutePath().normalize().toString(), now);

        if (RECENT.size() > SWEEP_THRESHOLD)
        {
            RECENT.entrySet().removeIf((e) -> now - e.getValue() > TTL_MS);
        }
    }

    public static boolean isSelfWrite(Path path)
    {
        if (path == null || RECENT.isEmpty())
        {
            return false;
        }

        String key = path.toAbsolutePath().normalize().toString();
        Long ts = RECENT.get(key);

        if (ts == null)
        {
            return false;
        }

        if (System.currentTimeMillis() - ts > TTL_MS)
        {
            RECENT.remove(key, ts);

            return false;
        }

        return true;
    }

    public static void clear()
    {
        RECENT.clear();
    }
}
