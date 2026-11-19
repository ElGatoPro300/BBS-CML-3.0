package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Client-side cache of commit graphs, per-commit diffs, branch head snapshots, and the
 * server commit index across films.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmCommitClient
{
    public static final class IndexEntry
    {
        public String id = "";
        public int count;
    }

    public static final class Graph
    {
        public final String filmId;
        public String head = "";
        public String current = FilmCommit.BRANCH_MAIN;
        public final List<FilmCommit> commits = new ArrayList<>();
        public final Map<String, String> branches = new LinkedHashMap<>();

        public Graph(String filmId)
        {
            this.filmId = filmId;
        }

        public FilmCommit find(String commitId)
        {
            for (FilmCommit commit : this.commits)
            {
                if (commit.id.equals(commitId))
                {
                    return commit;
                }
            }

            return null;
        }
    }

    private static final Map<String, Graph> GRAPHS = new ConcurrentHashMap<>();
    private static final Map<String, MapType> DIFFS = new ConcurrentHashMap<>();
    private static final Map<String, MapType> HEADS = new ConcurrentHashMap<>();
    private static final Map<String, String> HEAD_IDS = new ConcurrentHashMap<>();
    private static final List<IndexEntry> INDEX = new CopyOnWriteArrayList<>();

    private static int version;

    public static int version()
    {
        return version;
    }

    public static List<IndexEntry> index()
    {
        return Collections.unmodifiableList(INDEX);
    }

    public static Graph graph(String filmId)
    {
        return filmId == null ? null : GRAPHS.get(filmId);
    }

    public static MapType diff(String filmId, String commitId)
    {
        return DIFFS.get(filmId + "/" + commitId);
    }

    public static FilmCommit commit(String filmId, String commitId)
    {
        Graph graph = graph(filmId);

        return graph == null ? null : graph.find(commitId);
    }

    public static void setIndex(MapType data)
    {
        List<IndexEntry> entries = new ArrayList<>();
        ListType films = data.getList("films");

        for (int i = 0; i < films.size(); i++)
        {
            MapType map = films.getMap(i);
            IndexEntry entry = new IndexEntry();

            entry.id = map.getString("id");
            entry.count = map.getInt("count");

            if (!entry.id.isEmpty())
            {
                entries.add(entry);
            }
        }

        INDEX.clear();
        INDEX.addAll(entries);
        changed();
    }

    public static void setGraph(String filmId, MapType data)
    {
        Graph graph = new Graph(filmId);
        ListType commits = data.getList("commits");

        graph.head = data.getString("head");
        graph.current = data.getString("current", FilmCommit.BRANCH_MAIN);

        for (int i = 0; i < commits.size(); i++)
        {
            FilmCommit commit = FilmCommit.fromData(commits.getMap(i));

            if (!commit.id.isEmpty())
            {
                graph.commits.add(commit);
            }
        }

        MapType branches = data.getMap("branches");

        for (String branch : branches.keys())
        {
            graph.branches.put(branch, branches.getString(branch));
        }

        GRAPHS.put(filmId, graph);
        HEADS.remove(filmId);
        HEAD_IDS.remove(filmId);
        changed();
    }

    public static void setCurrentBranch(String filmId, String branch)
    {
        Graph graph = GRAPHS.get(filmId);

        if (graph == null || branch == null || branch.isEmpty() || branch.equals(graph.current))
        {
            return;
        }

        graph.current = branch;

        String head = graph.branches.get(branch);

        if (head != null)
        {
            graph.head = head;
        }

        HEADS.remove(filmId);
        HEAD_IDS.remove(filmId);
        changed();
    }

    public static void addCommit(String filmId, MapType data)
    {
        Graph graph = GRAPHS.get(filmId);

        if (graph == null)
        {
            return;
        }

        FilmCommit commit = FilmCommit.fromData(data);

        if (commit.id.isEmpty() || graph.find(commit.id) != null)
        {
            return;
        }

        graph.commits.add(commit);

        if (commit.branch != null && !commit.branch.isEmpty())
        {
            graph.branches.put(commit.branch, commit.id);
        }

        if (commit.branch != null && commit.branch.equals(graph.current))
        {
            graph.head = commit.id;
        }

        changed();
    }

    public static void renameCommit(String filmId, String commitId, String message)
    {
        Graph graph = GRAPHS.get(filmId);

        if (graph == null)
        {
            return;
        }

        FilmCommit commit = graph.find(commitId);

        if (commit != null)
        {
            commit.message = message;
            changed();
        }
    }

    public static void setColor(String filmId, String commitId, int color)
    {
        Graph graph = GRAPHS.get(filmId);

        if (graph == null)
        {
            return;
        }

        FilmCommit commit = graph.find(commitId);

        if (commit == null || commit.color == color)
        {
            return;
        }

        commit.color = color;
    }

    public static void setDiff(String filmId, String commitId, MapType data)
    {
        DIFFS.put(filmId + "/" + commitId, data);
        changed();
    }

    public static MapType head(String filmId)
    {
        Graph graph = graph(filmId);
        String head = HEAD_IDS.get(filmId);

        if (graph == null || head == null || !head.equals(graph.head))
        {
            return null;
        }

        return HEADS.get(filmId);
    }

    public static void setHead(String filmId, String head, MapType data)
    {
        HEAD_IDS.put(filmId, head);
        HEADS.put(filmId, data);
        changed();
    }

    public static void evictFilm(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        GRAPHS.remove(filmId);
        HEADS.remove(filmId);
        HEAD_IDS.remove(filmId);
        DIFFS.keySet().removeIf((k) -> k.startsWith(filmId + "/"));
        INDEX.removeIf((entry) -> filmId.equals(entry.id));
        changed();
    }

    public static void renameFilm(String oldId, String newId)
    {
        if (oldId == null || newId == null || oldId.isEmpty() || newId.isEmpty())
        {
            return;
        }

        GRAPHS.remove(oldId);
        HEADS.remove(oldId);
        HEAD_IDS.remove(oldId);
        DIFFS.keySet().removeIf((k) -> k.startsWith(oldId + "/"));

        for (IndexEntry entry : INDEX)
        {
            if (oldId.equals(entry.id))
            {
                entry.id = newId;
            }
        }

        changed();
    }

    public static void reset()
    {
        GRAPHS.clear();
        DIFFS.clear();
        HEADS.clear();
        HEAD_IDS.clear();
        INDEX.clear();
        changed();
    }

    private static void changed()
    {
        version += 1;
    }

    private FilmCommitClient()
    {}
}
