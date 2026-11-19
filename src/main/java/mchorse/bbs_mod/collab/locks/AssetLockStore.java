package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.collab.permissions.BbsOpStore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Pure Java store and JSON persistence for per-asset locks ({@code asset_locks.json}).
 */
public final class AssetLockStore
{
    public static final int MAX_MEMBERS = 256;
    public static final int MAX_LOCKS = 4096;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final boolean CASE_INSENSITIVE_FS = isCaseInsensitiveOs();

    private final Map<String, AssetLock> locks = new LinkedHashMap<>();
    private Path storagePath;
    private boolean dirty;
    private boolean active;

    private static boolean isCaseInsensitiveOs()
    {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

        return os.contains("win") || os.contains("mac");
    }

    public static String canonicalKey(AssetLockType type, String assetId)
    {
        String normalized = normalizeId(type, assetId);

        if (normalized == null)
        {
            return null;
        }

        if (CASE_INSENSITIVE_FS && type != AssetLockType.MODEL_BLOCK)
        {
            normalized = normalized.toLowerCase(Locale.ROOT);
        }

        return type.id + "\n" + normalized;
    }

    public static String normalizeId(AssetLockType type, String assetId)
    {
        if (type == null || assetId == null)
        {
            return null;
        }

        String id = assetId.trim();

        while (id.endsWith("/"))
        {
            id = id.substring(0, id.length() - 1);
        }

        if (id.isEmpty() || id.length() > 512 || id.contains("..") || id.startsWith("/") || id.indexOf('\n') >= 0)
        {
            return null;
        }

        if (type == AssetLockType.MODEL_BLOCK)
        {
            String[] parts = id.split("\\|");

            if (parts.length != 4 || parts[0].isEmpty())
            {
                return null;
            }

            try
            {
                int x = Integer.parseInt(parts[1]);
                int y = Integer.parseInt(parts[2]);
                int z = Integer.parseInt(parts[3]);

                return parts[0] + "|" + x + "|" + y + "|" + z;
            }
            catch (NumberFormatException e)
            {
                return null;
            }
        }

        return id;
    }

    private static UUID parseUuid(String value)
    {
        if (value == null || value.isEmpty())
        {
            return null;
        }

        try
        {
            return UUID.fromString(value);
        }
        catch (IllegalArgumentException e)
        {
            return null;
        }
    }

    private static String getString(JsonObject data, String name)
    {
        try
        {
            return data.has(name) && !data.get(name).isJsonNull() ? data.get(name).getAsString() : "";
        }
        catch (Exception e)
        {
            return "";
        }
    }

    public synchronized boolean isActive()
    {
        return this.active;
    }

    public synchronized void load(Path path)
    {
        this.locks.clear();
        this.storagePath = path;
        this.dirty = false;
        this.active = path != null;

        if (path == null || !Files.isRegularFile(path))
        {
            return;
        }

        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8))
        {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);

            if (root == null || !root.has("locks") || !root.get("locks").isJsonArray())
            {
                return;
            }

            for (JsonElement element : root.getAsJsonArray("locks"))
            {
                if (!element.isJsonObject())
                {
                    continue;
                }

                this.readLockEntry(element.getAsJsonObject());
            }
        }
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to load asset_locks.json: " + e);
        }
    }

    private void readLockEntry(JsonObject data)
    {
        AssetLockType type = AssetLockType.byId(getString(data, "type"));
        String id = normalizeId(type, getString(data, "id"));

        if (type == null || id == null)
        {
            return;
        }

        AssetLock lock = new AssetLock(type, id);

        lock.owner = parseUuid(getString(data, "owner"));
        lock.ownerName = AssetLock.cleanName(getString(data, "ownerName"));

        int modeOrdinal = data.has("mode") ? data.get("mode").getAsInt() : 0;
        AssetLockMode mode = AssetLockMode.byOrdinal(modeOrdinal);

        lock.mode = mode == null ? AssetLockMode.ALL : mode;

        this.readMembers(data, "whitelist", lock.whitelist);
        this.readMembers(data, "blacklist", lock.blacklist);

        String key = canonicalKey(type, id);

        if (key != null)
        {
            this.locks.put(key, lock);
        }
    }

    private void readMembers(JsonObject data, String name, Map<UUID, String> target)
    {
        if (!data.has(name) || !data.get(name).isJsonArray())
        {
            return;
        }

        for (JsonElement element : data.getAsJsonArray(name))
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            JsonObject member = element.getAsJsonObject();
            UUID id = parseUuid(getString(member, "id"));

            if (id != null && target.size() < MAX_MEMBERS)
            {
                target.put(id, AssetLock.cleanName(getString(member, "name")));
            }
        }
    }

    public synchronized void reset()
    {
        this.locks.clear();
        this.storagePath = null;
        this.dirty = false;
        this.active = false;
    }

    public synchronized AssetLock get(AssetLockType type, String assetId)
    {
        String key = canonicalKey(type, assetId);

        return key == null ? null : this.locks.get(key);
    }

    public synchronized List<AssetLock> snapshot()
    {
        List<AssetLock> copy = new ArrayList<>(this.locks.size());

        for (AssetLock lock : this.locks.values())
        {
            copy.add(lock.copy(lock.assetId));
        }

        return copy;
    }

    public synchronized boolean canEdit(UUID playerId, int permissionLevel, AssetLockType type, String assetId)
    {
        if (!this.active)
        {
            return true;
        }

        AssetLock lock = this.get(type, assetId);

        if (lock == null)
        {
            return true;
        }

        if (playerId != null && permissionLevel >= BbsOpStore.LEVEL_ADMIN)
        {
            return true;
        }

        return lock.allows(playerId);
    }

    public synchronized boolean hasLockedFilmUnder(String folder, UUID playerId, int permissionLevel)
    {
        if (!this.active || folder == null)
        {
            return false;
        }

        String prefix = folder.endsWith("/") ? folder : folder + "/";

        for (AssetLock lock : this.locks.values())
        {
            if (lock.type == AssetLockType.FILM
                && (lock.assetId.equals(folder) || lock.assetId.startsWith(prefix))
                && !this.canEdit(playerId, permissionLevel, AssetLockType.FILM, lock.assetId))
            {
                return true;
            }
        }

        return false;
    }

    public synchronized boolean set(UUID ownerId, String ownerName, AssetLockType type, String assetId, AssetLockMode mode, Map<UUID, String> members)
    {
        if (!this.active || ownerId == null || type == null)
        {
            return false;
        }

        String id = normalizeId(type, assetId);
        String key = canonicalKey(type, id);

        if (id == null || key == null)
        {
            return false;
        }

        AssetLock existing = this.locks.get(key);

        if (mode == null)
        {
            if (existing == null)
            {
                return false;
            }

            this.locks.remove(key);
            this.dirty = true;
            this.save();

            return true;
        }

        if (existing == null && this.locks.size() >= MAX_LOCKS)
        {
            return false;
        }

        AssetLock lock = existing;

        if (lock == null)
        {
            lock = new AssetLock(type, id);
            lock.owner = ownerId;
            lock.ownerName = AssetLock.cleanName(ownerName);
        }

        lock.mode = mode;

        if (mode != AssetLockMode.ALL)
        {
            Map<UUID, String> target = lock.listFor(mode);

            target.clear();

            if (members != null)
            {
                int count = 0;

                for (Map.Entry<UUID, String> entry : members.entrySet())
                {
                    if (entry.getKey() == null || count >= MAX_MEMBERS)
                    {
                        continue;
                    }

                    target.put(entry.getKey(), AssetLock.cleanName(entry.getValue()));
                    count++;
                }
            }
        }

        this.locks.put(key, lock);
        this.dirty = true;
        this.save();

        return true;
    }

    public synchronized void removeForAsset(AssetLockType type, String assetId)
    {
        String key = canonicalKey(type, assetId);

        if (key != null && this.locks.remove(key) != null)
        {
            this.dirty = true;
            this.save();
        }
    }

    public synchronized void rename(AssetLockType type, String oldId, String newId)
    {
        String normalizedNew = normalizeId(type, newId);
        String oldKey = canonicalKey(type, oldId);
        String newKey = canonicalKey(type, normalizedNew);

        if (oldKey == null || newKey == null || oldKey.equals(newKey) && normalizedNew.equals(oldId))
        {
            return;
        }

        AssetLock old = this.locks.remove(oldKey);

        if (old == null)
        {
            return;
        }

        this.locks.put(newKey, old.copy(normalizedNew));
        this.dirty = true;
        this.save();
    }

    public synchronized void renamePrefix(AssetLockType type, String oldPrefix, String newPrefix)
    {
        if (type == null || oldPrefix == null || newPrefix == null)
        {
            return;
        }

        String oldBase = oldPrefix.endsWith("/") ? oldPrefix.substring(0, oldPrefix.length() - 1) : oldPrefix;
        String newBase = newPrefix.endsWith("/") ? newPrefix.substring(0, newPrefix.length() - 1) : newPrefix;
        String from = oldBase + "/";
        List<AssetLock> moved = new ArrayList<>();

        for (AssetLock lock : new ArrayList<>(this.locks.values()))
        {
            if (lock.type != type)
            {
                continue;
            }

            if (lock.assetId.equals(oldBase) || lock.assetId.startsWith(from))
            {
                String key = canonicalKey(type, lock.assetId);

                if (key != null)
                {
                    this.locks.remove(key);
                }

                moved.add(lock);
            }
        }

        if (moved.isEmpty())
        {
            return;
        }

        for (AssetLock lock : moved)
        {
            String suffix = lock.assetId.equals(oldBase) ? "" : lock.assetId.substring(oldBase.length());
            String nextId = newBase + suffix;
            String key = canonicalKey(type, nextId);

            if (key != null)
            {
                this.locks.put(key, lock.copy(nextId));
            }
        }

        this.dirty = true;
        this.save();
    }

    public synchronized void save()
    {
        if (this.storagePath == null || !this.dirty)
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

            JsonObject root = new JsonObject();
            JsonArray array = new JsonArray();

            for (AssetLock lock : this.locks.values())
            {
                JsonObject data = new JsonObject();

                data.addProperty("type", lock.type.id);
                data.addProperty("id", lock.assetId);
                data.addProperty("owner", lock.owner == null ? "" : lock.owner.toString());
                data.addProperty("ownerName", lock.ownerName);
                data.addProperty("mode", lock.mode.ordinal());
                data.add("whitelist", this.writeMembers(lock.whitelist));
                data.add("blacklist", this.writeMembers(lock.blacklist));

                array.add(data);
            }

            root.add("locks", array);

            Path tmp = this.storagePath.resolveSibling(this.storagePath.getFileName() + ".tmp");

            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8))
            {
                GSON.toJson(root, writer);
            }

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
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to save asset_locks.json: " + e);
        }
    }

    private JsonArray writeMembers(Map<UUID, String> members)
    {
        JsonArray array = new JsonArray();

        for (Map.Entry<UUID, String> entry : members.entrySet())
        {
            JsonObject member = new JsonObject();

            member.addProperty("id", entry.getKey().toString());
            member.addProperty("name", entry.getValue());

            array.add(member);
        }

        return array;
    }
}
