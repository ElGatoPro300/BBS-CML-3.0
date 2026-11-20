package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Pure domain store for behavior log entries and seen players with atomic binary persistence.
 */
public final class BehaviorLogStore
{
    public static final String BYTES_KEY = "bytes";

    private static final int MAX_ITEMS = 64;
    private static final int MAX_OCCURRENCES = 128;

    private final List<BehaviorEntry> entries = new ArrayList<>();
    private final Map<UUID, PlayerRecord> players = new HashMap<>();

    private long nextId = 1L;
    private long version;
    private boolean dirty;
    private Path storagePath;

    public synchronized void reset()
    {
        this.entries.clear();
        this.players.clear();
        this.nextId = 1L;
        this.version = 0L;
        this.dirty = false;
        this.storagePath = null;
    }

    public synchronized void load(Path path, int limit)
    {
        this.reset();
        this.storagePath = path;

        if (path == null || !Files.isRegularFile(path))
        {
            return;
        }

        try
        {
            BaseType data = DataStorageUtils.readFromBytes(Files.readAllBytes(path));

            if (!(data instanceof MapType map))
            {
                return;
            }

            this.nextId = Math.max(1L, map.getLong("nextId"));
            this.version = map.getLong("version");

            ListType entryList = map.getList("entries");

            if (entryList != null)
            {
                for (int i = 0; i < entryList.size(); i++)
                {
                    BehaviorEntry entry = BehaviorEntry.fromData(entryList.getMap(i));

                    if (entry.playerId != null || entry.id > 0L)
                    {
                        this.entries.add(entry);
                    }
                }
            }

            ListType playerList = map.getList("players");

            if (playerList != null)
            {
                for (int i = 0; i < playerList.size(); i++)
                {
                    PlayerRecord record = PlayerRecord.fromData(playerList.getMap(i));

                    if (record.id != null)
                    {
                        this.players.put(record.id, record);
                    }
                }
            }

            this.enforceLimit(limit);

            for (BehaviorEntry entry : this.entries)
            {
                this.nextId = Math.max(this.nextId, entry.id + 1L);
            }
        }
        catch (Exception e)
        {
            System.err.println("[BBSCollab] Failed to load behavior log: " + e.getMessage());
        }
    }

    public synchronized void saveIfDirty()
    {
        if (this.dirty)
        {
            this.save();
        }
    }

    public synchronized void save()
    {
        if (this.storagePath == null)
        {
            return;
        }

        try
        {
            Path parent = this.storagePath.getParent();

            if (parent != null)
            {
                Files.createDirectories(parent);
            }

            MapType map = new MapType();

            map.putLong("nextId", this.nextId);
            map.putLong("version", this.version);

            ListType entryList = new ListType();

            for (BehaviorEntry entry : this.entries)
            {
                entryList.add(entry.toData(true));
            }

            map.put("entries", entryList);

            ListType playerList = new ListType();

            for (PlayerRecord record : this.players.values())
            {
                playerList.add(record.toData());
            }

            map.put("players", playerList);

            Path tmp = this.storagePath.resolveSibling(this.storagePath.getFileName() + ".tmp");

            Files.write(tmp, DataStorageUtils.writeToBytes(map));

            try
            {
                Files.move(tmp, this.storagePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException e)
            {
                Files.move(tmp, this.storagePath, StandardCopyOption.REPLACE_EXISTING);
            }

            this.dirty = false;
        }
        catch (Throwable e)
        {
            System.err.println("[BBSCollab] Failed to save behavior log: " + e.getMessage());
        }
    }

    public synchronized void onPlayerJoin(UUID id, String name, long time)
    {
        if (id == null)
        {
            return;
        }

        String safeName = name == null ? "" : name;
        PlayerRecord record = this.players.get(id);

        if (record == null)
        {
            this.players.put(id, new PlayerRecord(id, safeName, time));
        }
        else
        {
            record.name = safeName;
            record.lastSeen = time;
        }

        this.version += 1L;
        this.dirty = true;
    }

    public synchronized void record(UUID id, String name, long time, int type, int subType, String target, List<String> items, Map<String, String> extra, int limit)
    {
        if (id == null)
        {
            return;
        }

        this.touchPlayer(id, name == null ? "" : name, time);

        BehaviorEntry last = this.entries.isEmpty() ? null : this.entries.get(this.entries.size() - 1);
        String safeTarget = target == null ? "" : target;

        if (last != null
            && id.equals(last.playerId)
            && last.type == type
            && last.subType == subType
            && last.target.equals(safeTarget))
        {
            appendItems(last, items);
            appendOccurrence(last, time, items);
            last.time = time;
            mergeBytes(last, extra);
        }
        else
        {
            this.addEntry(id, name, time, type, subType, safeTarget, items, extra, limit);
        }

        this.version += 1L;
        this.dirty = true;
    }

    public synchronized void recordUnique(UUID id, String name, long time, int type, int subType, String target, List<String> items, Map<String, String> extra, int limit)
    {
        if (id == null)
        {
            return;
        }

        this.touchPlayer(id, name == null ? "" : name, time);
        this.addEntry(id, name, time, type, subType, target == null ? "" : target, items, extra, limit);

        this.version += 1L;
        this.dirty = true;
    }

    public synchronized boolean hasPendingRequest(String modelId)
    {
        for (int i = this.entries.size() - 1; i >= 0; i--)
        {
            BehaviorEntry entry = this.entries.get(i);

            if (entry.type == BehaviorType.OTHER.id
                && entry.subType == BehaviorType.SUB_REQUEST_MODEL_DELETE
                && entry.target.equals(modelId)
                && "pending".equals(entry.extra.get("status")))
            {
                return true;
            }
        }

        return false;
    }

    public synchronized BehaviorEntry find(long id)
    {
        for (int i = this.entries.size() - 1; i >= 0; i--)
        {
            BehaviorEntry entry = this.entries.get(i);

            if (entry.id == id)
            {
                return entry;
            }
        }

        return null;
    }

    public synchronized String findPlayerName(UUID playerId)
    {
        PlayerRecord record = this.players.get(playerId);

        return record == null ? null : record.name;
    }

    public synchronized void bump()
    {
        this.version += 1L;
        this.dirty = true;
    }

    public synchronized int removePlayerLogs(UUID playerId)
    {
        if (playerId == null)
        {
            return 0;
        }

        int removed = 0;

        for (int i = this.entries.size() - 1; i >= 0; i--)
        {
            if (playerId.equals(this.entries.get(i).playerId))
            {
                this.entries.remove(i);
                removed += 1;
            }
        }

        PlayerRecord record = this.players.get(playerId);

        if (record != null)
        {
            record.lastAction = 0L;
            record.everEdited = false;
        }

        this.version += 1L;
        this.dirty = true;

        return removed;
    }

    public synchronized MapType buildQuerySnapshot(
        long afterId,
        long clientVersion,
        boolean requesterIsOp,
        boolean manager,
        Predicate<UUID> onlinePredicate,
        Consumer<MapType> playerEnricher
    )
    {
        MapType map = new MapType();

        map.putLong("version", this.version);
        map.putBool("op", requesterIsOp);
        map.putBool("manager", manager);

        boolean full = clientVersion != this.version;
        long cutoff = full ? 0L : afterId;
        ListType behaviors = new ListType();

        for (BehaviorEntry entry : this.entries)
        {
            if (entry.id > cutoff)
            {
                behaviors.add(entry.toData(manager));
            }
        }

        map.putBool("reset", full);
        map.putBool("unchanged", !full);
        map.put("behaviors", behaviors);

        if (manager)
        {
            ListType playerList = new ListType();

            for (PlayerRecord record : this.players.values())
            {
                boolean isOnline = onlinePredicate == null || onlinePredicate.test(record.id);

                if (!isOnline && !record.everEdited)
                {
                    continue;
                }

                MapType playerData = record.toData();

                playerData.putBool("online", isOnline);

                if (playerEnricher != null)
                {
                    playerEnricher.accept(playerData);
                }

                playerList.add(playerData);
            }

            map.put("players", playerList);
            map.putBool("unchanged", false);
        }

        return map;
    }

    private void touchPlayer(UUID id, String name, long time)
    {
        PlayerRecord record = this.players.get(id);

        if (record == null)
        {
            record = new PlayerRecord(id, name, time);
            this.players.put(id, record);
        }

        record.name = name;
        record.lastSeen = time;
        record.lastAction = time;
        record.everEdited = true;
    }

    private void addEntry(UUID id, String name, long time, int type, int subType, String target, List<String> items, Map<String, String> extra, int limit)
    {
        BehaviorEntry entry = new BehaviorEntry(this.nextId++, time, id, name, type, subType, target);

        appendItems(entry, items);
        entry.occurrences.add(new BehaviorEntry.Occurrence(time, items));

        if (extra != null)
        {
            entry.extra.putAll(extra);
        }

        this.entries.add(entry);
        this.enforceLimit(limit);
    }

    private void enforceLimit(int limit)
    {
        int capped = Math.max(100, limit);

        while (this.entries.size() > capped)
        {
            this.entries.remove(0);
        }
    }

    private static void appendOccurrence(BehaviorEntry entry, long time, List<String> items)
    {
        if (entry.occurrences.size() >= MAX_OCCURRENCES)
        {
            entry.occurrences.remove(0);
            entry.extra.put("truncated", "1");
        }

        entry.occurrences.add(new BehaviorEntry.Occurrence(time, items));
    }

    private static void mergeBytes(BehaviorEntry last, Map<String, String> extra)
    {
        if (extra == null || !extra.containsKey(BYTES_KEY))
        {
            return;
        }

        long added;

        try
        {
            added = Long.parseLong(extra.get(BYTES_KEY));
        }
        catch (NumberFormatException e)
        {
            return;
        }

        long old = 0L;

        try
        {
            old = Long.parseLong(last.extra.getOrDefault(BYTES_KEY, "0"));
        }
        catch (NumberFormatException ignored)
        {}

        last.extra.put(BYTES_KEY, String.valueOf(old + added));
    }

    private static void appendItems(BehaviorEntry entry, List<String> items)
    {
        if (items == null)
        {
            return;
        }

        for (String item : items)
        {
            if (entry.items.size() >= MAX_ITEMS)
            {
                entry.extra.put("truncated", "1");

                break;
            }

            if (!entry.items.contains(item))
            {
                entry.items.add(item);
            }
        }
    }
}
