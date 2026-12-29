package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.commits.FilmCommitStorage.Store;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Per-player branch selection and isolated branch working copies backed by the per-film
 * {@code _together} sidecar directory, registered as {@link CollabFilmBranchBridge}'s handler.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmBranchStore implements CollabFilmBranchBridge.Handler
{
    private static final String WORKSPACES = "w";
    private static final String PLAYERS = "players.bin";
    private static final String EXTENSION = ".bin";
    private static final int MAIN_SAVE_ATTEMPTS = 3;

    private static final Map<String, Map<String, Film>> WORKING = new HashMap<>();
    private static final Map<String, Map<UUID, String>> PLAYER_BRANCHES = new HashMap<>();
    private static final Map<String, byte[]> LAST_SAVED = new HashMap<>();
    private static final Set<String> DIRTY = new LinkedHashSet<>();

    public static void install()
    {
        CollabFilmBranchBridge.setHandler(new FilmBranchStore());
    }

    public static synchronized String defaultBranchOf(String filmId)
    {
        Store store = FilmCommitStorage.get(filmId);

        if (store == null || store.current == null || store.current.isEmpty())
        {
            return FilmCommit.BRANCH_MAIN;
        }

        return store.current;
    }

    public static synchronized boolean isDefault(String filmId, String branch)
    {
        return defaultBranchOf(filmId).equals(branch);
    }

    public static synchronized String playerBranch(String filmId, UUID playerId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return FilmCommit.BRANCH_MAIN;
        }

        String fallback = defaultBranchOf(filmId);

        if (playerId == null)
        {
            return fallback;
        }

        Map<UUID, String> players = players(filmId);
        String branch = players.get(playerId);

        if (branch == null || branch.isEmpty())
        {
            return fallback;
        }

        if (!branchExists(filmId, branch) && !branch.equals(fallback))
        {
            return fallback;
        }

        return branch;
    }

    public static synchronized boolean setBranch(String filmId, UUID playerId, String branch)
    {
        if (playerId == null || branch == null || branch.isEmpty() || filmId == null || filmId.isEmpty())
        {
            return false;
        }

        String trimmed = branch.trim();

        if (!trimmed.equals(defaultBranchOf(filmId)) && !branchExists(filmId, trimmed))
        {
            return false;
        }

        Map<UUID, String> players = players(filmId);

        if (trimmed.equals(players.get(playerId)))
        {
            return true;
        }

        players.put(playerId, trimmed);
        savePlayers(filmId, players);

        return true;
    }

    public static synchronized Film workingFilm(String filmId, String branch)
    {
        String actual = normalize(filmId, branch);
        Map<String, Film> branches = WORKING.computeIfAbsent(filmId, (key) -> new HashMap<>());
        Film film = branches.get(actual);

        if (film != null)
        {
            return film;
        }

        if (actual.equals(defaultBranchOf(filmId)))
        {
            File mainFile = BBSMod.getFilms().getFile(filmId);
            File workspace = workspaceFile(filmId, actual);

            if (mainFile != null && mainFile.isFile()
                && (workspace == null || !workspace.isFile()
                || mainFile.lastModified() >= workspace.lastModified()))
            {
                film = BBSMod.getFilms().load(filmId);

                if (film != null)
                {
                    film.setId(filmId);
                }
            }
        }

        if (film == null)
        {
            film = loadWorkspace(filmId, actual);
        }

        if (film == null)
        {
            film = createFrom(filmId, actual, initialData(filmId, actual));
        }

        branches.put(actual, film);

        return film;
    }

    public static synchronized MapType workingData(String filmId, String branch)
    {
        Film film = workingFilm(filmId, branch);

        return film == null ? null : film.toData().asMap();
    }

    public static synchronized void putWorkingData(String filmId, String branch, MapType data)
    {
        if (data == null)
        {
            return;
        }

        String actual = normalize(filmId, branch);
        Film film = new Film();

        film.setId(filmId);

        try
        {
            film.fromData(data);
        }
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to apply branch data " + filmId + " / " + actual + ": " + e);

            return;
        }

        WORKING.computeIfAbsent(filmId, (key) -> new HashMap<>()).put(actual, film);
        DIRTY.add(workspaceKey(filmId, actual));
    }

    public static synchronized void markDirty(String filmId, String branch)
    {
        DIRTY.add(workspaceKey(filmId, normalize(filmId, branch)));
    }

    public static synchronized boolean saveBranch(String filmId, String branch)
    {
        return saveBranchInternal(filmId, branch, true) == SaveResult.WRITTEN;
    }

    public static synchronized boolean saveWorkspaceOnly(String filmId, String branch, MapType data)
    {
        if (data != null)
        {
            putWorkingData(filmId, branch, data);
        }

        return saveBranchInternal(filmId, branch, false) == SaveResult.WRITTEN;
    }

    private static SaveResult saveBranchInternal(String filmId, String branch, boolean writeMainFile)
    {
        String actual = normalize(filmId, branch);
        Map<String, Film> branches = WORKING.get(filmId);
        Film film = branches == null ? null : branches.get(actual);

        if (film == null)
        {
            return SaveResult.FAILED;
        }

        try
        {
            File folder = workspaceFolder(filmId);

            if (folder == null)
            {
                return SaveResult.FAILED;
            }

            folder.mkdirs();

            MapType data = film.toData().asMap();
            byte[] bytes = DataStorageUtils.writeToBytes(data);
            byte[] digest = digest(bytes);
            String savedKey = workspaceKey(filmId, actual);

            if (Arrays.equals(LAST_SAVED.get(savedKey), digest))
            {
                DIRTY.remove(savedKey);

                return SaveResult.UNCHANGED;
            }

            /* The default branch is in the file of the film too, which waits for the disk itself */
            boolean toMainFile = writeMainFile && isDefault(filmId, actual);

            FilmFolders.writeAtomic(new File(folder, branchKey(actual) + EXTENSION), bytes, !toMainFile);

            if (toMainFile && !saveMainFilmWithRetries(filmId, data))
            {
                return SaveResult.FAILED;
            }

            LAST_SAVED.put(savedKey, digest);
            DIRTY.remove(savedKey);

            return SaveResult.WRITTEN;
        }
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to save branch working copy " + filmId + " / " + actual + ": " + e);

            return SaveResult.FAILED;
        }
    }

    public static synchronized int saveAll()
    {
        int written = 0;

        for (String filmId : new HashMap<>(WORKING).keySet())
        {
            Map<String, Film> branches = WORKING.get(filmId);

            if (branches == null)
            {
                continue;
            }

            for (String branch : new HashMap<>(branches).keySet())
            {
                if (DIRTY.contains(workspaceKey(filmId, branch)) && saveBranch(filmId, branch))
                {
                    written += 1;
                }
            }
        }

        return written;
    }

    public static synchronized void unload()
    {
        WORKING.clear();
        PLAYER_BRANCHES.clear();
        LAST_SAVED.clear();
        DIRTY.clear();
    }

    public static synchronized void forgetFilm(String filmId)
    {
        WORKING.remove(filmId);
        PLAYER_BRANCHES.remove(filmId);

        String prefix = filmId + '\t';

        LAST_SAVED.keySet().removeIf((key) -> key.startsWith(prefix));
        DIRTY.removeIf((key) -> key.startsWith(prefix));
    }

    public static synchronized void renameFilm(String oldId, String newId)
    {
        Map<String, Film> branches = WORKING.remove(oldId);

        if (branches != null)
        {
            for (Film film : branches.values())
            {
                film.setId(newId);
            }

            WORKING.put(newId, branches);
        }

        Map<UUID, String> players = PLAYER_BRANCHES.remove(oldId);

        if (players != null)
        {
            PLAYER_BRANCHES.put(newId, players);
        }

        movePrefixedMap(LAST_SAVED, oldId, newId);
        movePrefixedSet(DIRTY, oldId, newId);
    }

    private static boolean branchExists(String filmId, String branch)
    {
        Store store = FilmCommitStorage.get(filmId);

        return store != null && branch != null && store.branches.containsKey(branch);
    }

    private static Map<UUID, String> players(String filmId)
    {
        Map<UUID, String> players = PLAYER_BRANCHES.get(filmId);

        if (players != null)
        {
            return players;
        }

        players = new HashMap<>();

        File folder = FilmFolders.togetherFolder(filmId);
        File file = folder == null ? null : new File(folder, PLAYERS);

        if (file != null && file.isFile())
        {
            try
            {
                BaseType data = DataStorageUtils.readFromBytes(Files.readAllBytes(file.toPath()));

                if (data != null && data.isMap())
                {
                    MapType map = data.asMap();

                    for (String key : map.keys())
                    {
                        try
                        {
                            players.put(UUID.fromString(key), map.getString(key));
                        }
                        catch (IllegalArgumentException ignored)
                        {}
                    }
                }
            }
            catch (Exception ignored)
            {}
        }

        PLAYER_BRANCHES.put(filmId, players);

        return players;
    }

    private static void savePlayers(String filmId, Map<UUID, String> players)
    {
        try
        {
            File folder = FilmFolders.togetherFolder(filmId);

            if (folder == null)
            {
                return;
            }

            folder.mkdirs();

            MapType map = new MapType();

            for (Map.Entry<UUID, String> entry : players.entrySet())
            {
                map.putString(entry.getKey().toString(), entry.getValue());
            }

            FilmFolders.writeAtomic(new File(folder, PLAYERS), DataStorageUtils.writeToBytes(map));
        }
        catch (Exception ignored)
        {}
    }

    private static boolean saveMainFilmWithRetries(String filmId, MapType data)
    {
        for (int attempt = 0; attempt < MAIN_SAVE_ATTEMPTS; attempt++)
        {
            try
            {
                return BBSMod.getFilms().save(filmId, data);
            }
            catch (Exception e)
            {
                if (attempt >= MAIN_SAVE_ATTEMPTS - 1)
                {
                    System.err.println("[BBS Collab] Failed saving default branch file " + filmId + ": " + e);

                    return false;
                }

                try
                {
                    Thread.sleep(100L * (attempt + 1));
                }
                catch (InterruptedException interrupted)
                {
                    Thread.currentThread().interrupt();

                    return false;
                }
            }
        }

        return false;
    }

    private static Film createFrom(String filmId, String branch, MapType data)
    {
        Film film = new Film();

        film.setId(filmId);

        if (data != null)
        {
            try
            {
                film.fromData(data);
            }
            catch (Exception e)
            {
                System.err.println("[BBS Collab] Failed to read initial branch data " + filmId + " / " + branch + ": " + e);
            }
        }

        return film;
    }

    private static Film loadWorkspace(String filmId, String branch)
    {
        File file = workspaceFile(filmId, branch);

        if (file == null || !file.isFile())
        {
            return null;
        }

        try
        {
            BaseType data = DataStorageUtils.readFromBytes(Files.readAllBytes(file.toPath()));

            if (data == null || !data.isMap())
            {
                return null;
            }

            Film film = new Film();

            film.setId(filmId);
            film.fromData(data);

            return film;
        }
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to read branch working copy " + filmId + " / " + branch + ": " + e);

            return null;
        }
    }

    private static MapType initialData(String filmId, String branch)
    {
        Store store = FilmCommitStorage.get(filmId);

        if (store == null || branch.equals(store.current))
        {
            Film main = BBSMod.getFilms().exists(filmId) ? BBSMod.getFilms().load(filmId) : null;

            if (main != null)
            {
                return main.toData().asMap();
            }

            if (store == null)
            {
                return null;
            }
        }

        String head = store.branchHead(branch);

        if (head != null && !head.isEmpty())
        {
            return FilmCommitStorage.snapshot(store, head);
        }

        return null;
    }

    private static File workspaceFolder(String filmId)
    {
        File folder = FilmFolders.togetherFolder(filmId);

        return folder == null ? null : new File(folder, WORKSPACES);
    }

    private static File workspaceFile(String filmId, String branch)
    {
        File folder = workspaceFolder(filmId);

        return folder == null ? null : new File(folder, branchKey(branch) + EXTENSION);
    }

    private static String workspaceKey(String filmId, String branch)
    {
        return filmId + '\t' + branchKey(branch);
    }

    private static String normalize(String filmId, String branch)
    {
        String fallback = defaultBranchOf(filmId);

        if (branch == null || branch.isEmpty())
        {
            return fallback;
        }

        if (!branch.equals(fallback) && !branchExists(filmId, branch))
        {
            return fallback;
        }

        return branch;
    }

    private static byte[] digest(byte[] bytes)
    {
        try
        {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        }
        catch (Exception e)
        {
            byte[] fallback = new byte[4];
            int hash = Arrays.hashCode(bytes);

            fallback[0] = (byte) (hash >>> 24);
            fallback[1] = (byte) (hash >>> 16);
            fallback[2] = (byte) (hash >>> 8);
            fallback[3] = (byte) hash;

            return fallback;
        }
    }

    private static String branchKey(String branch)
    {
        try
        {
            byte[] bytes = MessageDigest.getInstance("SHA-1").digest(branch.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();

            for (byte b : bytes)
            {
                builder.append(String.format("%02x", b & 0xFF));
            }

            return builder.toString();
        }
        catch (Exception e)
        {
            return Integer.toHexString(branch.hashCode());
        }
    }

    private static void movePrefixedMap(Map<String, byte[]> map, String oldId, String newId)
    {
        String oldPrefix = oldId + '\t';
        String newPrefix = newId + '\t';
        Map<String, byte[]> moved = new HashMap<>();

        map.keySet().removeIf((key) ->
        {
            if (key.startsWith(oldPrefix))
            {
                moved.put(newPrefix + key.substring(oldPrefix.length()), map.get(key));

                return true;
            }

            return false;
        });
        map.putAll(moved);
    }

    private static void movePrefixedSet(Set<String> set, String oldId, String newId)
    {
        String oldPrefix = oldId + '\t';
        String newPrefix = newId + '\t';
        Set<String> moved = new LinkedHashSet<>();

        set.removeIf((key) ->
        {
            if (key.startsWith(oldPrefix))
            {
                moved.add(newPrefix + key.substring(oldPrefix.length()));

                return true;
            }

            return false;
        });
        set.addAll(moved);
    }

    private FilmBranchStore()
    {}

    @Override
    public String defaultBranch(String filmId)
    {
        return defaultBranchOf(filmId);
    }

    @Override
    public String branchOf(String filmId, UUID playerId)
    {
        return playerBranch(filmId, playerId);
    }

    @Override
    public boolean isDefaultBranch(String filmId, String branch)
    {
        return isDefault(filmId, branch);
    }

    @Override
    public Film working(String filmId, String branch)
    {
        return workingFilm(filmId, branch);
    }

    @Override
    public void setWorking(String filmId, String branch, MapType data)
    {
        putWorkingData(filmId, branch, data);
    }

    @Override
    public void syncWorkspace(String filmId, String branch, MapType data)
    {
        saveWorkspaceOnly(filmId, branch, data);
    }

    @Override
    public boolean save(String filmId, String branch, Film workingFilm)
    {
        if (workingFilm != null)
        {
            putWorkingData(filmId, branch, workingFilm.toData().asMap());
        }

        synchronized (FilmBranchStore.class)
        {
            return saveBranchInternal(filmId, branch, true) != SaveResult.FAILED;
        }
    }

    private enum SaveResult
    {
        WRITTEN, UNCHANGED, FAILED
    }
}
