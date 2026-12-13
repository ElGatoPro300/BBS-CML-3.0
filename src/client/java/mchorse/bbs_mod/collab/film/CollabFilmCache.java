package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.commits.FilmCommitClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.utils.manager.BackupPolicy;
import mchorse.bbs_mod.utils.manager.storage.CompressedDataStorage;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded client-side in-memory film cache and rotating local emergency backups
 * written during remote server editing sessions.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabFilmCache
{
    private static final int MAX_CACHED_FILMS = 8;
    private static final int BACKUP_SLOTS = 10;
    private static final long BRANCH_CHECKOUT_TIMEOUT_MS = 5000L;

    private static final Map<String, MapType> FILM_DATA_CACHE = Collections.synchronizedMap(new LinkedHashMap<String, MapType>(16, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, MapType> eldest)
        {
            return this.size() > MAX_CACHED_FILMS;
        }
    });

    private static final ConcurrentHashMap<String, String> FILM_BRANCHES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> PENDING_BRANCH_CHECKOUTS = new ConcurrentHashMap<>();
    private static volatile String activeCachedLoadFilmId = "";

    public static String getFilmBranch(String filmId)
    {
        return filmId == null ? "" : FILM_BRANCHES.getOrDefault(filmId, "");
    }

    public static void setFilmBranch(String filmId, String branch)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        String previous;

        if (branch == null || branch.isEmpty())
        {
            previous = FILM_BRANCHES.remove(filmId);
        }
        else
        {
            previous = FILM_BRANCHES.put(filmId, branch);
            FilmCommitClient.setCurrentBranch(filmId, branch);
        }

        if (previous != null && !previous.equals(branch))
        {
            CollabPresenceClient.clearFilmBranchState(filmId);
        }
    }

    public static void markPendingCheckout(String filmId, String branch)
    {
        if (filmId != null && !filmId.isEmpty() && branch != null && !branch.isEmpty())
        {
            PENDING_BRANCH_CHECKOUTS.put(filmId, branch + '\t' + System.currentTimeMillis());
        }
    }

    public static void clearPendingCheckout(String filmId)
    {
        if (filmId != null)
        {
            PENDING_BRANCH_CHECKOUTS.remove(filmId);
        }
    }

    public static String pendingCheckoutBranch(String filmId)
    {
        String pending = filmId == null ? null : PENDING_BRANCH_CHECKOUTS.get(filmId);

        if (pending == null)
        {
            return null;
        }

        int tab = pending.indexOf('\t');
        long at;

        try
        {
            at = Long.parseLong(tab < 0 ? pending : pending.substring(tab + 1));
        }
        catch (NumberFormatException ignored)
        {
            PENDING_BRANCH_CHECKOUTS.remove(filmId);

            return null;
        }

        if (System.currentTimeMillis() - at > BRANCH_CHECKOUT_TIMEOUT_MS)
        {
            PENDING_BRANCH_CHECKOUTS.remove(filmId);

            return null;
        }

        return tab < 0 ? pending : pending.substring(0, tab);
    }

    public static MapType getCachedFilmData(String filmId, String branch)
    {
        if (filmId == null || filmId.isEmpty() || branch == null || branch.isEmpty())
        {
            return null;
        }

        synchronized (FILM_DATA_CACHE)
        {
            return FILM_DATA_CACHE.get(cacheKey(filmId, branch));
        }
    }

    public static MapType getCachedFilmData(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return null;
        }

        String branch = getFilmBranch(filmId);

        synchronized (FILM_DATA_CACHE)
        {
            if (!branch.isEmpty())
            {
                MapType direct = FILM_DATA_CACHE.get(cacheKey(filmId, branch));

                if (direct != null)
                {
                    return direct;
                }
            }

            return FILM_DATA_CACHE.get(cacheKey(filmId, ""));
        }
    }

    public static void putCachedFilmData(String filmId, String branch, BaseType data)
    {
        if (filmId == null || filmId.isEmpty() || data == null || !data.isMap())
        {
            return;
        }

        String effectiveBranch = branch == null ? "" : branch;
        BaseType copy = data.copy();

        if (!copy.isMap())
        {
            return;
        }

        synchronized (FILM_DATA_CACHE)
        {
            FILM_DATA_CACHE.put(cacheKey(filmId, effectiveBranch), copy.asMap());
        }
    }

    public static void evict(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        String prefix = filmId + "|";

        synchronized (FILM_DATA_CACHE)
        {
            FILM_DATA_CACHE.keySet().removeIf((k) -> k.startsWith(prefix));
        }

        FILM_BRANCHES.remove(filmId);
        PENDING_BRANCH_CHECKOUTS.remove(filmId);
        FilmCommitClient.evictFilm(filmId);
    }

    public static void rename(String oldId, String newId)
    {
        if (oldId == null || newId == null || oldId.isEmpty() || newId.isEmpty())
        {
            return;
        }

        String oldBranch = FILM_BRANCHES.remove(oldId);

        if (oldBranch != null)
        {
            FILM_BRANCHES.put(newId, oldBranch);
        }

        String oldPrefix = oldId + "|";
        String newPrefix = newId + "|";

        synchronized (FILM_DATA_CACHE)
        {
            Map<String, MapType> moved = new LinkedHashMap<>();

            FILM_DATA_CACHE.entrySet().removeIf((entry) ->
            {
                if (!entry.getKey().startsWith(oldPrefix))
                {
                    return false;
                }

                moved.put(newPrefix + entry.getKey().substring(oldPrefix.length()), entry.getValue());

                return true;
            });

            FILM_DATA_CACHE.putAll(moved);
        }

        PENDING_BRANCH_CHECKOUTS.remove(oldId);
        FilmCommitClient.renameFilm(oldId, newId);
    }

    public static void beginCachedLoad(String filmId)
    {
        activeCachedLoadFilmId = filmId == null ? "" : filmId;
    }

    public static void endCachedLoad()
    {
        activeCachedLoadFilmId = "";
    }

    public static boolean isCachedFilmLoad(String filmId)
    {
        return filmId != null && !filmId.isEmpty() && filmId.equals(activeCachedLoadFilmId);
    }

    public static void writePeriodicClientBackup(Film film)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (film == null || film.getId() == null || film.getId().isEmpty()
            || !CollabFilmClientNetwork.isConnected() || mc.getServer() != null)
        {
            return;
        }

        try
        {
            File folder = getBackupFolder(mc, film.getId());
            String baseName = sanitizePathPart(film.getId());
            String stamp = new SimpleDateFormat("yyyy_MM_dd_HH_mm_ss", Locale.ROOT).format(new Date());
            File target = new File(folder, baseName + "." + stamp + ".dat");
            MapType snapshot = film.toData().asMap();
            int maxBackups = BBSSettings.editorMaxBackups != null ? BBSSettings.editorMaxBackups.get() : BACKUP_SLOTS;

            putCachedFilmData(film.getId(), getFilmBranch(film.getId()), snapshot);
            folder.mkdirs();
            new CompressedDataStorage().save(target, snapshot);
            BackupPolicy.pruneOldBackups(folder, baseName, ".dat", maxBackups > 0 ? maxBackups : BACKUP_SLOTS);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static List<BackupPolicy.BackupEntry> listLocalClientBackups(String filmId)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || filmId == null || filmId.isEmpty())
        {
            return Collections.emptyList();
        }

        File folder = getBackupFolder(mc, filmId);
        String baseName = sanitizePathPart(filmId);

        return BackupPolicy.listBackups(folder, baseName, ".dat");
    }

    public static MapType loadLocalClientBackup(String filmId, String fileName)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc == null || filmId == null || filmId.isEmpty() || fileName == null || fileName.isEmpty())
        {
            return null;
        }

        File folder = getBackupFolder(mc, filmId);
        String baseName = sanitizePathPart(filmId);
        File target = BackupPolicy.resolveSafeBackupFile(folder, baseName, ".dat", fileName);

        if (target == null)
        {
            return null;
        }

        try
        {
            return new CompressedDataStorage().load(target);
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return null;
        }
    }

    public static void reset()
    {
        synchronized (FILM_DATA_CACHE)
        {
            FILM_DATA_CACHE.clear();
        }

        FILM_BRANCHES.clear();
        PENDING_BRANCH_CHECKOUTS.clear();
        activeCachedLoadFilmId = "";
    }

    private static File getBackupFolder(MinecraftClient mc, String filmId)
    {
        ServerInfo info = mc.getCurrentServerEntry();
        String serverName = info == null ? "" : info.name;

        if (serverName == null || serverName.isBlank())
        {
            serverName = "collab_remote";
        }

        File savesDir = new File(mc.runDirectory, "saves");
        File serverDir = new File(savesDir, sanitizePathPart(serverName));

        return new File(serverDir, "collab_film_backups/" + sanitizePathPart(filmId));
    }

    private static String sanitizePathPart(String input)
    {
        String cleaned = input == null ? "" : input.replaceAll("[\\\\/:*?\"<>|]", "_").trim();

        return cleaned.isEmpty() ? "unnamed" : cleaned;
    }

    private static String cacheKey(String filmId, String branch)
    {
        return filmId + "|" + (branch == null ? "" : branch);
    }

    private CollabFilmCache()
    {}
}
