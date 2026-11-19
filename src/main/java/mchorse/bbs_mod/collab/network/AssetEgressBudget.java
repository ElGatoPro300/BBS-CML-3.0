package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.utils.TokenBucket;

/**
 * Shared server-wide outbound rate limiter reading {@link BBSSettings#assetEgressKbps}.
 */
public final class AssetEgressBudget
{
    private static final TokenBucket BUCKET = new TokenBucket(0L);
    private static volatile int cachedKbps = -1;

    private AssetEgressBudget()
    {}

    public static void throttle(int bytes)
    {
        refreshRate();

        long waitNs = BUCKET.reserve(bytes);

        if (waitNs <= 0L)
        {
            return;
        }

        long ms = waitNs / 1_000_000L;
        int ns = (int) (waitNs % 1_000_000L);

        try
        {
            Thread.sleep(ms, ns);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
    }

    public static void reset()
    {
        cachedKbps = -1;
        BUCKET.reset();
    }

    private static void refreshRate()
    {
        int kbps = BBSSettings.assetEgressKbps == null ? 0 : Math.max(0, BBSSettings.assetEgressKbps.get());

        if (kbps != cachedKbps)
        {
            synchronized (AssetEgressBudget.class)
            {
                if (kbps != cachedKbps)
                {
                    cachedKbps = kbps;
                    BUCKET.setRate(kbps * 1024L);
                }
            }
        }
    }
}
