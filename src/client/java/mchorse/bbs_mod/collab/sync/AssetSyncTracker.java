package mchorse.bbs_mod.collab.sync;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single client-side source of truth for asset sync progress and phase transitions.
 */
public final class AssetSyncTracker
{
    public static final long HOLD_AFTER_DONE_MS = 1500L;
    private static final long ACTIVE_TIMEOUT_MS = 30_000L;
    private static final long PENDING_TIMEOUT_MS = 300_000L;
    private static final long PUSH_RETENTION_MS = 3000L;

    private static final Map<String, AssetState> ASSETS = new ConcurrentHashMap<>();
    private static volatile Phase phase = Phase.IDLE;
    private static volatile long finishedAt = 0L;

    private AssetSyncTracker()
    {}

    public static void beginScan()
    {
        ASSETS.clear();
        phase = Phase.SCANNING;
        finishedAt = 0L;
    }

    public static void abort()
    {
        ASSETS.clear();
        phase = Phase.IDLE;
        finishedAt = 0L;
    }

    public static void abortIfEmpty()
    {
        if (phase == Phase.SCANNING && ASSETS.isEmpty())
        {
            phase = Phase.IDLE;
            finishedAt = 0L;
        }
    }

    public static void reset()
    {
        ASSETS.clear();
        phase = Phase.IDLE;
        finishedAt = 0L;
    }

    public static void pending(String key, Dir dir)
    {
        if (key == null || key.isEmpty())
        {
            return;
        }

        ASSETS.compute(key, (k, old) ->
        {
            AssetState s = old != null ? old : new AssetState(dir);

            s.dir = dir;
            s.state = State.PENDING;
            s.updatedAt = System.currentTimeMillis();

            return s;
        });

        wakeFromScan();
    }

    public static void active(String key, Dir dir)
    {
        if (key == null || key.isEmpty())
        {
            return;
        }

        AssetState s = ASSETS.get(key);

        if (s == null)
        {
            s = new AssetState(dir);
            ASSETS.put(key, s);
        }

        s.state = State.ACTIVE;
        s.updatedAt = System.currentTimeMillis();
        wakeFromScan();
    }

    public static void done(String key)
    {
        if (key == null || key.isEmpty())
        {
            return;
        }

        AssetState s = ASSETS.get(key);

        if (s == null)
        {
            s = new AssetState(Dir.PUSH);
            ASSETS.put(key, s);
        }

        s.state = State.DONE;
        s.updatedAt = System.currentTimeMillis();
        wakeFromScan();
        maybeFinish();
    }

    public static void error(String key)
    {
        if (key == null || key.isEmpty())
        {
            return;
        }

        AssetState s = ASSETS.get(key);

        if (s == null)
        {
            s = new AssetState(Dir.DOWNLOAD);
            ASSETS.put(key, s);
        }

        s.state = State.ERROR;
        s.updatedAt = System.currentTimeMillis();
        wakeFromScan();
        maybeFinish();
    }

    public static Phase getPhase()
    {
        return phase;
    }

    public static long getFinishedAt()
    {
        return finishedAt;
    }

    public static AssetState get(String key)
    {
        return key == null ? null : ASSETS.get(key);
    }

    public static float globalProgress()
    {
        int total = 0;
        int settled = 0;

        for (AssetState s : ASSETS.values())
        {
            if (s.dir == Dir.PUSH)
            {
                continue;
            }

            total += 1;

            if (s.state == State.DONE || s.state == State.ERROR)
            {
                settled += 1;
            }
        }

        return total == 0 ? 0F : (float) settled / (float) total;
    }

    public static boolean hasErrors()
    {
        for (AssetState s : ASSETS.values())
        {
            if (s.state == State.ERROR)
            {
                return true;
            }
        }

        return false;
    }

    public static void tick()
    {
        long now = System.currentTimeMillis();

        if (phase == Phase.FINISHED && finishedAt > 0L && now - finishedAt > HOLD_AFTER_DONE_MS)
        {
            ASSETS.clear();
            phase = Phase.IDLE;
            finishedAt = 0L;

            return;
        }

        ASSETS.entrySet().removeIf((e) -> e.getValue().dir == Dir.PUSH
            && e.getValue().state == State.DONE
            && now - e.getValue().updatedAt > PUSH_RETENTION_MS);

        boolean expired = false;

        for (AssetState state : ASSETS.values())
        {
            long limit = state.state == State.ACTIVE ? ACTIVE_TIMEOUT_MS : PENDING_TIMEOUT_MS;

            if ((state.state == State.ACTIVE || state.state == State.PENDING) && now - state.updatedAt > limit)
            {
                state.state = State.ERROR;
                state.updatedAt = now;
                expired = true;
            }
        }

        if (expired)
        {
            wakeFromScan();
            maybeFinish();
        }
    }

    private static void wakeFromScan()
    {
        if (phase != Phase.SYNCING)
        {
            phase = Phase.SYNCING;
            finishedAt = 0L;
        }
    }

    private static synchronized void maybeFinish()
    {
        if (phase != Phase.SYNCING)
        {
            return;
        }

        for (AssetState s : ASSETS.values())
        {
            if (s.dir == Dir.PUSH)
            {
                continue;
            }

            if (s.state == State.PENDING || s.state == State.ACTIVE)
            {
                return;
            }
        }

        phase = Phase.FINISHED;
        finishedAt = System.currentTimeMillis();
    }

    public enum Phase
    {
        IDLE, SCANNING, SYNCING, FINISHED
    }

    public enum Dir
    {
        DOWNLOAD, UPLOAD, PUSH
    }

    public enum State
    {
        PENDING, ACTIVE, DONE, ERROR
    }

    public static final class AssetState
    {
        public volatile Dir dir;
        public volatile State state;
        public volatile long updatedAt;

        AssetState(Dir dir)
        {
            this.dir = dir;
            this.state = State.PENDING;
            this.updatedAt = System.currentTimeMillis();
        }
    }
}
