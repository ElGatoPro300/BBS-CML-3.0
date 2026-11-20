package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.network.ServerPacketCrusher;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player pool of {@link ServerPacketCrusher} instances.
 *
 * <p>Chunked payloads use client-chosen integer IDs starting at 0, so isolating crushers by
 * sender UUID prevents concurrent uploads from different players from splicing together.</p>
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class ServerCrusherPool
{
    private static final Map<UUID, ServerPacketCrusher> CRUSHERS = new ConcurrentHashMap<>();

    private ServerCrusherPool()
    {}

    public static ServerPacketCrusher get(UUID playerId)
    {
        return CRUSHERS.computeIfAbsent(playerId, (id) -> new ServerPacketCrusher());
    }

    public static void remove(UUID playerId)
    {
        if (playerId != null)
        {
            CRUSHERS.remove(playerId);
        }
    }

    public static void reset()
    {
        CRUSHERS.clear();
    }
}
