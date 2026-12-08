package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.collab.commits.FilmCommitStorage.Store;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Operations over a film's commit graph and branches: commit creation, branching, rollback/reset,
 * squash, commit rename/recolor, and graph serialization for clients.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmCommitService
{
    public static final String BRANCH_MAIN = FilmCommit.BRANCH_MAIN;

    public static final int ROLLBACK_KEEP = 0;
    public static final int ROLLBACK_DELETE = 1;
    public static final int RESET_KEEP = 2;
    public static final int RESET_DELETE = 3;

    public static boolean sameContent(MapType a, MapType b)
    {
        if (a == b)
        {
            return true;
        }

        if (a == null || b == null)
        {
            return false;
        }

        return Objects.equals(withoutTimeSpent(a), withoutTimeSpent(b));
    }

    public static boolean isValidBranchName(String name)
    {
        if (name == null)
        {
            return false;
        }

        String trimmed = name.trim();

        if (trimmed.isEmpty() || trimmed.length() > FilmCommit.MAX_BRANCH || trimmed.equals("HEAD"))
        {
            return false;
        }

        for (int i = 0; i < trimmed.length(); i++)
        {
            char c = trimmed.charAt(i);

            if (!(Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.' || c == '/'))
            {
                return false;
            }
        }

        return !trimmed.startsWith("-") && !trimmed.endsWith("/");
    }

    public static FilmCommit commit(String filmId, MapType data, String authorId, String authorName, long now, String message, String branch)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);

            if (store == null || data == null)
            {
                return null;
            }

            String target = branch == null ? "" : branch.trim();

            if (!store.branches.containsKey(target))
            {
                target = store.current;
            }

            FilmCommit head = store.find(store.branches.get(target));
            MapType headData = head == null ? null : FilmCommitStorage.snapshot(store, head.id);

            if (headData != null && sameContent(headData, data))
            {
                return null;
            }

            String trimmed = message == null ? "" : message.trim();

            if (trimmed.length() > FilmCommit.MAX_MESSAGE)
            {
                trimmed = trimmed.substring(0, FilmCommit.MAX_MESSAGE);
            }

            return writeCommit(store, data, head, headData, authorId, authorName, now, FilmCommit.KIND_MANUAL, trimmed, target);
        }
    }

    public static boolean createBranch(String filmId, String name, String commitId)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);

            if (store == null || !isValidBranchName(name))
            {
                return false;
            }

            String trimmed = name.trim();

            if (store.branches.containsKey(trimmed))
            {
                return false;
            }

            FilmCommit commit = (commitId == null || commitId.isEmpty())
                ? store.find(store.branchHead(store.current))
                : store.find(commitId);

            if (commit == null && !store.commits.isEmpty())
            {
                commit = store.commits.get(store.commits.size() - 1);
            }

            if (commit == null)
            {
                return false;
            }

            store.branches.put(trimmed, commit.id);
            FilmCommitStorage.save(store);

            return true;
        }
    }

    public static MapType rollback(String filmId, String commitId, int mode)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);
            FilmCommit target = store == null ? null : store.find(commitId);

            if (target == null)
            {
                return null;
            }

            boolean reset = mode == RESET_KEEP || mode == RESET_DELETE;
            boolean drop = mode == ROLLBACK_DELETE || mode == RESET_DELETE;
            String branch = target.branch == null || target.branch.isEmpty() ? store.current : target.branch;
            String to = reset ? target.id : target.parent();

            if (to == null || to.isEmpty())
            {
                return null;
            }

            MapType data = FilmCommitStorage.snapshot(store, to);

            if (data == null)
            {
                return null;
            }

            List<String> removed = collectRemovedOnRollback(store, target, branch, reset, drop);

            store.branches.put(branch, to);
            pruneDroppedCommits(store, removed, to);
            FilmCommitStorage.save(store);

            return data;
        }
    }

    public static FilmCommit squash(String filmId, String targetId, String authorId, String authorName, String message)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);
            FilmCommit target = store == null ? null : store.find(targetId);

            if (target == null)
            {
                return null;
            }

            String branch = target.branch == null || target.branch.isEmpty() ? store.current : target.branch;
            FilmCommit head = store.find(store.branchHead(branch));

            if (head == null || head.id.equals(target.id))
            {
                return null;
            }

            List<FilmCommit> removed = collectSquashRange(store, head, target, branch);

            if (removed == null)
            {
                return null;
            }

            MapType data = FilmCommitStorage.snapshot(store, head.id);

            if (data == null)
            {
                return null;
            }

            FilmCommit parent = target.parent().isEmpty() ? null : store.find(target.parent());
            String text = message == null || message.isEmpty() ? target.message : message;
            FilmCommit squashed = writeCommit(store, data, parent, null, authorId, authorName, target.time, FilmCommit.KIND_MANUAL, text, branch);

            if (squashed == null)
            {
                return null;
            }

            squashed.color = target.color;

            for (FilmCommit commit : removed)
            {
                store.commits.remove(commit);
                FilmCommitStorage.deleteCommitFiles(store, commit.id);
            }

            FilmCommitStorage.save(store);

            return squashed;
        }
    }

    public static boolean rename(String filmId, String commitId, String message)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);
            FilmCommit commit = store == null ? null : store.find(commitId);

            if (commit == null)
            {
                return false;
            }

            String trimmed = message == null ? "" : message.trim();

            if (trimmed.isEmpty() || trimmed.length() > FilmCommit.MAX_MESSAGE)
            {
                return false;
            }

            commit.message = trimmed;
            FilmCommitStorage.save(store);

            return true;
        }
    }

    public static boolean setColor(String filmId, String commitId, int color)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);
            FilmCommit commit = store == null ? null : store.find(commitId);

            if (commit == null)
            {
                return false;
            }

            int opaque = Colors.opaque(color);

            if (commit.color != opaque)
            {
                commit.color = opaque;
                FilmCommitStorage.save(store);
            }

            return true;
        }
    }

    public static String authorOf(String filmId, String commitId)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);
            FilmCommit commit = store == null ? null : store.find(commitId);

            return commit == null ? null : commit.authorId;
        }
    }

    public static String branchHead(String filmId, String branch)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);

            return store == null ? null : store.branchHead(branch);
        }
    }

    public static String branchOfCommit(String filmId, String commitId)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);
            FilmCommit commit = store == null ? null : store.find(commitId);

            return commit == null ? null : commit.branch;
        }
    }

    public static MapType list(String filmId)
    {
        synchronized (FilmCommitStorage.class)
        {
            Store store = FilmCommitStorage.get(filmId);

            if (store == null)
            {
                return null;
            }

            MapType map = new MapType();
            String defaultHead = store.branchHead(store.current);

            map.putString("film", filmId);
            map.putString("head", defaultHead == null ? "" : defaultHead);
            map.putString("current", store.current);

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

            return map;
        }
    }

    private static List<String> collectRemovedOnRollback(Store store, FilmCommit target, String branch, boolean reset, boolean drop)
    {
        List<String> removed = new ArrayList<>();

        if (!drop)
        {
            return removed;
        }

        if (reset)
        {
            String id = store.branchHead(branch);

            while (id != null && !id.equals(target.id))
            {
                FilmCommit commit = store.find(id);

                if (commit == null || heldByAnotherBranch(store, id, branch))
                {
                    break;
                }

                removed.add(id);
                id = commit.parent();
            }
        }
        else if (!heldByAnotherBranch(store, target.id, branch))
        {
            removed.add(target.id);
        }

        return removed;
    }

    private static void pruneDroppedCommits(Store store, List<String> removed, String reattachTarget)
    {
        if (removed.isEmpty())
        {
            return;
        }

        for (String id : removed)
        {
            FilmCommit commit = store.find(id);

            if (commit != null)
            {
                store.commits.remove(commit);
            }

            FilmCommitStorage.deleteCommitFiles(store, id);
        }

        for (FilmCommit commit : store.commits)
        {
            for (int i = commit.parents.size() - 1; i >= 0; i--)
            {
                if (removed.contains(commit.parents.get(i)))
                {
                    commit.parents.remove(i);

                    if (!commit.parents.contains(reattachTarget))
                    {
                        commit.parents.add(reattachTarget);
                    }
                }
            }
        }
    }

    private static List<FilmCommit> collectSquashRange(Store store, FilmCommit head, FilmCommit target, String branch)
    {
        List<FilmCommit> removed = new ArrayList<>();
        FilmCommit current = head;

        while (current != null && !current.id.equals(target.id))
        {
            removed.add(current);

            String parent = current.parent();

            current = parent.isEmpty() ? null : store.find(parent);
        }

        if (current == null)
        {
            return null;
        }

        removed.add(target);

        Set<String> removedIds = new HashSet<>();

        for (FilmCommit commit : removed)
        {
            if (heldByAnotherBranch(store, commit.id, branch))
            {
                return null;
            }

            removedIds.add(commit.id);
        }

        for (FilmCommit commit : store.commits)
        {
            if (removedIds.contains(commit.id))
            {
                continue;
            }

            for (String parent : commit.parents)
            {
                if (removedIds.contains(parent))
                {
                    return null;
                }
            }
        }

        return removed;
    }

    private static boolean heldByAnotherBranch(Store store, String commitId, String branch)
    {
        for (Map.Entry<String, String> entry : store.branches.entrySet())
        {
            if (!entry.getKey().equals(branch) && entry.getValue().equals(commitId))
            {
                return true;
            }
        }

        return false;
    }

    private static FilmCommit writeCommit(Store store, MapType data, FilmCommit head, MapType headData, String authorId,
        String authorName, long now, int kind, String message, String branch)
    {
        MapType before = headData;

        if (head != null && before == null)
        {
            before = FilmCommitStorage.snapshot(store, head.id);
        }

        MapType diff = FilmDiffBuilder.diff(before, data);
        FilmCommit commit = new FilmCommit();

        commit.filmId = store.filmId;
        commit.branch = branch;
        commit.authorId = authorId == null ? "" : authorId;
        commit.authorName = authorName == null ? "" : authorName;
        commit.time = now;
        commit.kind = kind;
        commit.stats = diff.getMap("stats");
        /* Keep auto-generated messages empty so clients render localized summaries in each viewer's language */
        commit.message = message == null ? "" : message;

        if (head != null)
        {
            commit.parents.add(head.id);
        }

        byte[] bytes = DataStorageUtils.writeToBytes(data);

        commit.id = FilmCommitStorage.hash(bytes, commit.parents, commit.authorId, commit.time);

        try
        {
            File snapshotFile = FilmCommitStorage.file(store, FilmCommitStorage.SNAPSHOTS, commit.id);
            File diffFile = FilmCommitStorage.file(store, FilmCommitStorage.DIFFS, commit.id);

            FilmFolders.writeAtomic(snapshotFile, bytes);
            FilmFolders.writeAtomic(diffFile, DataStorageUtils.writeToBytes(diff));
            store.cacheSnapshot(commit.id, data);
        }
        catch (IOException e)
        {
            System.err.println("[BBS Collab] Failed to write film commit \"" + commit.id + "\": " + e);

            return null;
        }

        store.commits.add(commit);
        store.branches.put(commit.branch, commit.id);
        FilmCommitStorage.trim(store);
        FilmCommitStorage.save(store);

        return commit;
    }

    private static MapType withoutTimeSpent(MapType data)
    {
        MapType copy = new MapType();

        for (String key : data.keys())
        {
            if (!"time_spent_active".equals(key))
            {
                copy.put(key, data.get(key));
            }
        }

        return copy;
    }

    private FilmCommitService()
    {}
}
