package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Persistent disk storage and in-memory index cache for per-film commit histories, snapshots,
 * and diffs stored inside each film's {@code _together} sidecar directory.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmCommitStorage
{
    public static final String INDEX = "index.bin";
    public static final String SNAPSHOTS = "s";
    public static final String DIFFS = "d";
    public static final String EXTENSION = ".bin";
    public static final int FORMAT = 1;
    public static final int MAX_COMMITS = 300;

    private static final Map<String, Store> STORES = new HashMap<>();

    public static final class Store
    {
        public final String filmId;
        public final File folder;
        public final List<FilmCommit> commits = new ArrayList<>();
        public final Map<String, String> branches = new HashMap<>();

        public String current = FilmCommit.BRANCH_MAIN;
        public String cachedSnapshotId = "";
        public MapType cachedSnapshot;

        Store(String filmId, File folder)
        {
            this.filmId = filmId;
            this.folder = folder;
        }

        public void cacheSnapshot(String id, MapType data)
        {
            this.cachedSnapshotId = id == null ? "" : id;
            this.cachedSnapshot = data;
        }

        public MapType cachedSnapshot(String id)
        {
            return id != null && id.equals(this.cachedSnapshotId) ? this.cachedSnapshot : null;
        }

        public void forgetSnapshot(String id)
        {
            if (id != null && id.equals(this.cachedSnapshotId))
            {
                this.cachedSnapshotId = "";
                this.cachedSnapshot = null;
            }
        }

        public String branchHead(String branch)
        {
            return branch == null ? null : this.branches.get(branch);
        }

        public FilmCommit find(String id)
        {
            if (id == null || id.isEmpty())
            {
                return null;
            }

            for (FilmCommit commit : this.commits)
            {
                if (commit.id.equals(id))
                {
                    return commit;
                }
            }

            return null;
        }
    }

    public static synchronized Store get(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return null;
        }

        Store store = STORES.get(filmId);

        if (store != null)
        {
            return store;
        }

        File folder = FilmFolders.togetherFolder(filmId);

        if (folder == null)
        {
            return null;
        }

        store = new Store(filmId, folder);
        migrateLegacy(store);
        load(store);
        STORES.put(filmId, store);

        return store;
    }

    public static void save(Store store)
    {
        try
        {
            store.folder.mkdirs();

            MapType map = new MapType();

            map.putInt("v", FORMAT);

            ListType commits = new ListType();

            for (FilmCommit commit : store.commits)
            {
                commits.add(commit.toData());
            }

            map.put("commits", commits);

            MapType branches = new MapType();

            for (Map.Entry<String, String> entry : store.branches.entrySet())
            {
                branches.putString(entry.getKey(), entry.getValue());
            }

            map.put("branches", branches);
            map.putString("current", store.current);
            FilmFolders.writeAtomic(new File(store.folder, INDEX), DataStorageUtils.writeToBytes(map));
        }
        catch (IOException e)
        {
            System.err.println("[BBS Collab] Failed to save film commits of \"" + store.filmId + "\": " + e);
        }
    }

    public static File file(Store store, String kind, String commitId)
    {
        return new File(new File(store.folder, kind), commitId + EXTENSION);
    }

    public static MapType snapshot(Store store, String commitId)
    {
        if (store == null || commitId == null || commitId.isEmpty())
        {
            return null;
        }

        MapType cached = store.cachedSnapshot(commitId);

        if (cached != null)
        {
            return cached;
        }

        File file = file(store, SNAPSHOTS, commitId);

        if (!file.isFile())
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

            store.cacheSnapshot(commitId, data.asMap());

            return data.asMap();
        }
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to read film snapshot \"" + commitId + "\": " + e);

            return null;
        }
    }

    public static synchronized MapType diff(String filmId, String commitId)
    {
        Store store = get(filmId);

        if (store == null || commitId == null || commitId.isEmpty())
        {
            return null;
        }

        File file = file(store, DIFFS, commitId);

        if (!file.isFile())
        {
            return null;
        }

        try
        {
            BaseType data = DataStorageUtils.readFromBytes(Files.readAllBytes(file.toPath()));

            return data == null || !data.isMap() ? null : data.asMap();
        }
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to read film commit diff \"" + commitId + "\": " + e);

            return null;
        }
    }

    public static synchronized MapType index()
    {
        MapType map = new MapType();
        ListType films = new ListType();
        Set<String> listed = new HashSet<>();
        File root = FilmFolders.filmRoot();

        if (root != null && root.isDirectory())
        {
            collect(root, root, films, listed);
            collectLegacy(root, films, listed);
        }

        map.put("films", films);

        return map;
    }

    public static void deleteCommitFiles(Store store, String commitId)
    {
        store.forgetSnapshot(commitId);
        file(store, SNAPSHOTS, commitId).delete();
        file(store, DIFFS, commitId).delete();
    }

    public static void trim(Store store)
    {
        while (store.commits.size() > MAX_COMMITS)
        {
            FilmCommit oldest = store.commits.get(0);

            if (store.branches.containsValue(oldest.id))
            {
                return;
            }

            store.commits.remove(0);
            deleteCommitFiles(store, oldest.id);
        }
    }

    public static synchronized void unload()
    {
        STORES.clear();
    }

    public static synchronized void deleteFilm(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        STORES.remove(filmId);
        FilmFolders.deleteRecursively(FilmFolders.togetherFolder(filmId));

        File legacy = FilmFolders.legacyFolder(filmId);

        if (legacy != null && legacy.isDirectory())
        {
            FilmFolders.deleteRecursively(legacy);
            FilmFolders.deleteEmptyParents(legacy, FilmFolders.filmRoot());
        }
    }

    public static synchronized void renameFilm(String oldId, String newId)
    {
        if (oldId == null || newId == null || oldId.isEmpty() || newId.isEmpty() || oldId.equals(newId))
        {
            return;
        }

        File from = FilmFolders.togetherFolder(oldId);
        File to = FilmFolders.togetherFolder(newId);

        if (to == null)
        {
            return;
        }

        if (from != null && from.isDirectory())
        {
            if (FilmFolders.hasEntries(to))
            {
                System.err.println("[BBS Collab] Film commit folder already exists for " + newId + "; leaving " + oldId + " untouched");

                return;
            }

            FilmFolders.deleteRecursively(to);

            if (!FilmFolders.move(from, to))
            {
                return;
            }

            FilmFolders.deleteEmptyParents(from, FilmFolders.sidecarFolder(oldId));
        }
        else
        {
            File legacy = FilmFolders.legacyFolder(oldId);

            if (legacy != null && legacy.isDirectory())
            {
                if (FilmFolders.hasEntries(to))
                {
                    System.err.println("[BBS Collab] Film commit folder already exists for " + newId + "; leaving " + oldId + " untouched");

                    return;
                }

                FilmFolders.deleteRecursively(to);

                if (FilmFolders.move(legacy, to))
                {
                    FilmFolders.deleteEmptyParents(legacy, FilmFolders.filmRoot());
                }
            }
        }

        Store old = STORES.remove(oldId);

        if (old != null)
        {
            Store renamed = new Store(newId, to);

            renamed.commits.addAll(old.commits);
            renamed.branches.putAll(old.branches);
            renamed.current = old.current;
            renamed.cachedSnapshotId = old.cachedSnapshotId;
            renamed.cachedSnapshot = old.cachedSnapshot;

            for (FilmCommit commit : renamed.commits)
            {
                commit.filmId = newId;
            }

            STORES.put(newId, renamed);
            save(renamed);
        }
        else
        {
            STORES.remove(newId);
        }
    }

    public static String hash(byte[] snapshot, List<String> parents, String author, long time)
    {
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            digest.update(snapshot);

            for (String parent : parents)
            {
                digest.update(parent.getBytes(StandardCharsets.UTF_8));
            }

            digest.update(author.getBytes(StandardCharsets.UTF_8));
            digest.update(Long.toString(time).getBytes(StandardCharsets.UTF_8));

            byte[] bytes = digest.digest();
            StringBuilder builder = new StringBuilder();

            for (int i = 0; i < 5; i++)
            {
                builder.append(String.format("%02x", Integer.valueOf(bytes[i] & 0xFF)));
            }

            return builder.toString();
        }
        catch (Exception e)
        {
            return Integer.toHexString((snapshot.length + author.hashCode() + (int) time) & 0xFFFFFF);
        }
    }

    private static void migrateLegacy(Store store)
    {
        File legacy = FilmFolders.legacyFolder(store.filmId);

        if (legacy == null || !legacy.isDirectory() || legacy.equals(store.folder))
        {
            return;
        }

        if (new File(store.folder, INDEX).isFile())
        {
            return;
        }

        File[] children = legacy.listFiles();

        if (children == null || children.length == 0)
        {
            FilmFolders.deleteEmptyParents(legacy, FilmFolders.filmRoot());

            return;
        }

        try
        {
            Files.createDirectories(store.folder.toPath());
        }
        catch (IOException e)
        {
            System.err.println("[BBS Collab] Failed to create commit folder " + store.folder + ": " + e);

            return;
        }

        for (File child : children)
        {
            mergeLegacy(child, new File(store.folder, child.getName()));
        }

        FilmFolders.deleteEmptyParents(legacy, FilmFolders.filmRoot());
    }

    private static void mergeLegacy(File from, File to)
    {
        if (!from.exists())
        {
            return;
        }

        if (!to.exists())
        {
            FilmFolders.move(from, to);

            return;
        }

        if (from.isDirectory() && to.isDirectory())
        {
            File[] children = from.listFiles();

            if (children != null)
            {
                for (File child : children)
                {
                    mergeLegacy(child, new File(to, child.getName()));
                }
            }
        }
    }

    private static void load(Store store)
    {
        File file = new File(store.folder, INDEX);

        if (!file.isFile())
        {
            return;
        }

        try
        {
            BaseType data = DataStorageUtils.readFromBytes(Files.readAllBytes(file.toPath()));

            if (data == null || !data.isMap())
            {
                return;
            }

            MapType map = data.asMap();
            ListType commits = map.getList("commits");

            for (int i = 0; i < commits.size(); i++)
            {
                FilmCommit commit = FilmCommit.fromData(commits.getMap(i));

                if (!commit.id.isEmpty())
                {
                    commit.filmId = store.filmId;
                    store.commits.add(commit);
                }
            }

            MapType branches = map.getMap("branches");

            for (String branch : branches.keys())
            {
                store.branches.put(branch, branches.getString(branch));
            }

            if (!store.branches.containsKey(FilmCommit.BRANCH_MAIN) && !store.commits.isEmpty())
            {
                store.branches.put(FilmCommit.BRANCH_MAIN, store.commits.get(store.commits.size() - 1).id);
            }

            String current = map.getString("current", FilmCommit.BRANCH_MAIN);

            store.current = store.branches.containsKey(current) ? current : FilmCommit.BRANCH_MAIN;
        }
        catch (Exception e)
        {
            System.err.println("[BBS Collab] Failed to load film commits of \"" + store.filmId + "\": " + e);
        }
    }

    private static void collect(File root, File folder, ListType films, Set<String> listed)
    {
        File[] children = folder.listFiles();

        if (children == null)
        {
            return;
        }

        for (File child : children)
        {
            if (!child.isDirectory())
            {
                continue;
            }

            String name = child.getName();

            if (FilmFolders.TOGETHER.equals(name))
            {
                if (new File(child, INDEX).isFile())
                {
                    collectFilm(root, child, films, listed);
                }

                continue;
            }

            if (!FilmFolders.LEGACY.equals(name))
            {
                collect(root, child, films, listed);
            }
        }
    }

    private static void collectFilm(File root, File together, ListType films, Set<String> listed)
    {
        String filmId = FilmFolders.filmIdOfTogetherFolder(root, together);

        if (filmId == null || !BBSMod.getFilms().exists(filmId) || !listed.add(filmId))
        {
            return;
        }

        Store store = get(filmId);

        if (store != null && !store.commits.isEmpty())
        {
            addFilmEntry(films, filmId, store.commits.size());
        }
    }

    private static void collectLegacy(File root, ListType films, Set<String> listed)
    {
        File legacy = new File(root, FilmFolders.LEGACY);

        if (!legacy.isDirectory())
        {
            return;
        }

        List<String> ids = new ArrayList<>();

        collectLegacyIds(legacy, legacy, ids);

        for (String filmId : ids)
        {
            if (!listed.add(filmId) || !BBSMod.getFilms().exists(filmId))
            {
                continue;
            }

            Store store = get(filmId);

            if (store != null && !store.commits.isEmpty())
            {
                addFilmEntry(films, filmId, store.commits.size());
            }
        }
    }

    private static void collectLegacyIds(File root, File folder, List<String> ids)
    {
        File[] children = folder.listFiles();

        if (children == null)
        {
            return;
        }

        for (File child : children)
        {
            if (!child.isDirectory())
            {
                continue;
            }

            if (new File(child, INDEX).isFile())
            {
                ids.add(root.toPath().relativize(child.toPath()).toString().replace(File.separatorChar, '/'));
            }
            else
            {
                collectLegacyIds(root, child, ids);
            }
        }
    }

    private static void addFilmEntry(ListType films, String filmId, int count)
    {
        MapType entry = new MapType();

        entry.putString("id", filmId);
        entry.putInt("count", count);
        films.add(entry);
    }

    private FilmCommitStorage()
    {}
}
