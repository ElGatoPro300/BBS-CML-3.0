package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpStore;
import mchorse.bbs_mod.platform.Players;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side mirror of server asset locks and known players.
 */
public final class AssetLockClient
{
    private static final Map<String, AssetLock> LOCKS = new LinkedHashMap<>();
    private static final Map<UUID, String> KNOWN_PLAYERS = new LinkedHashMap<>();

    private static String currentFilmId;

    public static void sync(List<AssetLock> incoming, Map<UUID, String> players)
    {
        LOCKS.clear();

        if (incoming != null)
        {
            for (AssetLock lock : incoming)
            {
                if (lock == null || lock.type == null || lock.assetId == null)
                {
                    continue;
                }

                String key = AssetLockStore.canonicalKey(lock.type, lock.assetId);

                if (key != null)
                {
                    LOCKS.put(key, lock);
                }
            }
        }

        KNOWN_PLAYERS.clear();

        if (players != null)
        {
            KNOWN_PLAYERS.putAll(players);
        }
    }

    public static void reset()
    {
        LOCKS.clear();
        KNOWN_PLAYERS.clear();
        currentFilmId = null;
    }

    public static void setCurrentFilm(String filmId)
    {
        currentFilmId = filmId;
    }

    public static String getCurrentFilm()
    {
        return currentFilmId;
    }

    public static boolean isCurrentFilmLocked()
    {
        return currentFilmId != null && !canEdit(AssetLockType.FILM, currentFilmId);
    }

    public static boolean isFilmFolderLocked(String folder, Iterable<String> filmIds)
    {
        if (folder == null || folder.isEmpty() || !BbsOpClientState.isConnected() || canManage())
        {
            return false;
        }

        String normalized = AssetLockStore.normalizeId(AssetLockType.FILM, folder);

        if (normalized == null)
        {
            return false;
        }

        String prefix = normalized + "/";

        for (AssetLock lock : LOCKS.values())
        {
            if (lock.type == AssetLockType.FILM
                && (lock.assetId.equals(normalized) || lock.assetId.startsWith(prefix))
                && isLockedForSelf(AssetLockType.FILM, lock.assetId))
            {
                return true;
            }
        }

        if (filmIds != null)
        {
            for (String id : filmIds)
            {
                if ((id.equals(normalized) || id.startsWith(prefix)) && isLockedForSelf(AssetLockType.FILM, id))
                {
                    return true;
                }
            }
        }

        return false;
    }

    public static Map<UUID, String> getKnownPlayers()
    {
        return Collections.unmodifiableMap(new LinkedHashMap<>(KNOWN_PLAYERS));
    }

    public static List<AssetLock> getAllLocks()
    {
        return Collections.unmodifiableList(new ArrayList<>(LOCKS.values()));
    }

    public static boolean canManage()
    {
        return BbsOpClientState.isConnected() && BbsOpClientState.getLevel() >= BbsOpStore.LEVEL_ADMIN;
    }

    public static AssetLock get(AssetLockType type, String assetId)
    {
        String key = AssetLockStore.canonicalKey(type, assetId);

        return key == null ? null : LOCKS.get(key);
    }

    public static boolean canEdit(AssetLockType type, String assetId)
    {
        if (type == null || assetId == null || assetId.isEmpty() || !BbsOpClientState.isConnected())
        {
            return true;
        }

        AssetLock lock = get(type, assetId);

        if (lock == null)
        {
            return true;
        }

        if (canManage())
        {
            return true;
        }

        Minecraft mc = Minecraft.getInstance();
        UUID self = mc.player == null ? null : mc.player.getUUID();

        return lock.allows(self);
    }

    public static boolean isLockedForSelf(AssetLockType type, String assetId)
    {
        return get(type, assetId) != null && !canEdit(type, assetId);
    }

    public static boolean isOwnLock(AssetLockType type, String assetId)
    {
        AssetLock lock = get(type, assetId);

        if (lock == null || lock.owner == null)
        {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        UUID self = mc.player == null ? null : mc.player.getUUID();

        return lock.owner.equals(self);
    }

    public static void applyLocal(AssetLockType type, String assetId, AssetLockMode mode, Map<UUID, String> members)
    {
        if (type == null || assetId == null || mode == null)
        {
            return;
        }

        String id = AssetLockStore.normalizeId(type, assetId);
        String key = AssetLockStore.canonicalKey(type, id);

        if (id == null || key == null)
        {
            return;
        }

        AssetLock lock = LOCKS.get(key);

        if (lock == null)
        {
            Minecraft mc = Minecraft.getInstance();

            lock = new AssetLock(type, id);
            lock.owner = mc.player == null ? null : mc.player.getUUID();
            lock.ownerName = mc.player == null ? "" : Players.name(mc.player.getGameProfile());
        }

        lock.mode = mode;

        if (mode != AssetLockMode.ALL && members != null)
        {
            Map<UUID, String> target = lock.listFor(mode);

            target.clear();
            target.putAll(members);
        }

        LOCKS.put(key, lock);
    }

    public static void removeLocal(AssetLockType type, String assetId)
    {
        String key = AssetLockStore.canonicalKey(type, assetId);

        if (key != null)
        {
            LOCKS.remove(key);
        }
    }

    public static boolean canEditModelPath(String path)
    {
        String modelId = extractModelId(path);

        return modelId == null || canEdit(AssetLockType.MODEL, modelId);
    }

    public static String extractModelId(String path)
    {
        if (path == null || !path.startsWith("models/"))
        {
            return null;
        }

        String rest = path.substring("models/".length());
        int slash = rest.indexOf('/');
        String modelId = slash < 0 ? rest : rest.substring(0, slash);

        return modelId.isEmpty() ? null : modelId;
    }

    private AssetLockClient()
    {}
}
