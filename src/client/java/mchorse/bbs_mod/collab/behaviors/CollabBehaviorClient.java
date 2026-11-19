package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.collab.network.CollabBehaviorClientNetwork;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side cache of behavior log entries, known players, and manager flags
 * populated from {@link CollabBehaviorClientNetwork} snapshots.
 */
public final class CollabBehaviorClient
{
    private static final List<PlayerRecord> PLAYERS = new ArrayList<>();
    private static final List<BehaviorEntry> ENTRIES = new ArrayList<>();
    private static long lastId = 0L;
    private static long version = -1L;
    private static boolean operator = false;
    private static boolean manager = false;
    private static long lastUpdatedMs = 0L;

    public static synchronized void reset()
    {
        PLAYERS.clear();
        ENTRIES.clear();
        lastId = 0L;
        version = -1L;
        operator = false;
        manager = false;
        lastUpdatedMs = 0L;
    }

    public static synchronized void applySnapshot(MapType map)
    {
        if (map == null)
        {
            return;
        }

        operator = map.getBool("op");
        manager = map.getBool("manager") || operator;

        long incomingVersion = map.getLong("version");
        boolean reset = map.getBool("reset");

        if (reset)
        {
            ENTRIES.clear();
            lastId = 0L;
        }

        boolean changed = !map.getBool("unchanged");

        if (changed)
        {
            PLAYERS.clear();

            ListType playersList = map.getList("players");

            if (playersList != null)
            {
                for (int i = 0; i < playersList.size(); i++)
                {
                    if (!playersList.get(i).isMap())
                    {
                        continue;
                    }

                    PlayerRecord record = PlayerRecord.fromData(playersList.getMap(i));

                    if (record != null)
                    {
                        PLAYERS.add(record);
                    }
                }
            }
        }

        ListType entriesList = map.getList("behaviors");

        if (entriesList != null)
        {
            Map<Long, BehaviorEntry> byId = new LinkedHashMap<>();

            for (BehaviorEntry existing : ENTRIES)
            {
                byId.put(existing.id, existing);
            }

            for (int i = 0; i < entriesList.size(); i++)
            {
                if (!entriesList.get(i).isMap())
                {
                    continue;
                }

                BehaviorEntry entry = BehaviorEntry.fromData(entriesList.getMap(i));

                if (entry != null)
                {
                    byId.put(entry.id, entry);

                    if (entry.id > lastId)
                    {
                        lastId = entry.id;
                    }
                }
            }

            ENTRIES.clear();
            ENTRIES.addAll(byId.values());
        }

        version = incomingVersion;
        lastUpdatedMs = System.currentTimeMillis();
    }

    public static void requestRefresh(boolean force)
    {
        long afterId;
        long currentVersion;

        synchronized (CollabBehaviorClient.class)
        {
            afterId = force ? 0L : lastId;
            currentVersion = force ? -1L : version;
        }

        CollabBehaviorClientNetwork.sendBehaviorQuery(afterId, currentVersion);
    }

    public static synchronized List<PlayerRecord> getPlayers()
    {
        return new ArrayList<>(PLAYERS);
    }

    public static synchronized List<BehaviorEntry> getEntries()
    {
        return Collections.unmodifiableList(new ArrayList<>(ENTRIES));
    }

    public static synchronized boolean isOperator()
    {
        return operator;
    }

    public static synchronized boolean isManager()
    {
        return manager;
    }

    public static synchronized long getLastUpdatedMs()
    {
        return lastUpdatedMs;
    }

    public static synchronized PlayerRecord findPlayer(UUID id)
    {
        if (id == null)
        {
            return null;
        }

        for (PlayerRecord record : PLAYERS)
        {
            if (id.equals(record.id))
            {
                return record;
            }
        }

        return null;
    }

    public static synchronized boolean hasPendingDeleteRequest(String modelId)
    {
        if (modelId == null || modelId.isEmpty())
        {
            return false;
        }

        for (BehaviorEntry entry : ENTRIES)
        {
            if (entry.type == BehaviorType.OTHER.id
                && entry.subType == BehaviorType.SUB_REQUEST_MODEL_DELETE
                && modelId.equals(entry.target))
            {
                String status = entry.extra.get("status");

                if (status == null || status.isEmpty() || "pending".equals(status))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private CollabBehaviorClient()
    {}
}
