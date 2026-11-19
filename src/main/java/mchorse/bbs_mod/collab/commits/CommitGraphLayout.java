package mchorse.bbs_mod.collab.commits;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure domain DAG lane and active-line layout computation for film commit graphs.
 * Places main on lane 0 and alternates secondary branches around it without UI dependencies.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CommitGraphLayout
{
    /** Input graph data for a single film column. */
    public static final class FilmColumnInput
    {
        public final String filmId;
        public final String currentBranch;
        public final String headId;
        public final Map<String, String> branches;
        public final List<FilmCommit> commits;

        public FilmColumnInput(String filmId, String currentBranch, String headId, Map<String, String> branches, List<FilmCommit> commits)
        {
            this.filmId = filmId == null ? "" : filmId;
            this.currentBranch = currentBranch == null ? "" : currentBranch;
            this.headId = headId == null ? "" : headId;
            this.branches = branches == null ? Map.of() : branches;
            this.commits = commits == null ? List.of() : commits;
        }
    }

    /** Computed layout node positioned in (column, row, lane) space with screen pixel coordinates filled during rendering. */
    public static final class Node
    {
        public String filmId = "";
        public FilmCommit commit;
        public int lane;
        public int row;
        public int column;
        public int x;
        public int y;
        public final List<int[]> parents = new ArrayList<>();
        public boolean tip;
        public boolean active = true;
    }

    /** Result of laying out all visible film columns along a shared vertical timeline. */
    public static final class Result
    {
        public final List<Node> nodes = new ArrayList<>();
        public final Map<String, Integer> maxAbsLanes = new HashMap<>();
    }

    public static Result build(List<FilmColumnInput> columns)
    {
        Result result = new Result();

        if (columns == null || columns.isEmpty())
        {
            return result;
        }

        List<Node> all = new ArrayList<>();
        Map<String, Node> byId = new HashMap<>();

        for (int column = 0; column < columns.size(); column++)
        {
            addColumnNodes(column, columns.get(column), all, byId);
        }

        all.sort((a, b) -> Long.compare(b.commit.time, a.commit.time));

        /* Display is oldest-top / newest-bottom along the shared time axis. */
        for (int i = 0; i < all.size(); i++)
        {
            all.get(i).row = all.size() - 1 - i;
        }

        resolveParents(all, byId);
        markActiveLines(columns, all);

        result.nodes.addAll(all);

        for (Node node : all)
        {
            result.maxAbsLanes.merge(node.filmId, Math.abs(node.lane), Math::max);
        }

        return result;
    }

    /** Compute contiguous un-obstructed intervals along an axis-aligned edge segment so lines stop cleanly around intermediate nodes. */
    public static List<int[]> splitObstructedSegment(List<Node> nodes, int nodeRadiusHalf, boolean vertical, int fixed, int low, int high)
    {
        List<int[]> bands = new ArrayList<>();

        for (Node node : nodes)
        {
            if ((vertical ? node.x : node.y) != fixed)
            {
                continue;
            }

            int center = vertical ? node.y : node.x;
            int a = center - nodeRadiusHalf;
            int b = center + nodeRadiusHalf + 1;

            if (b > low && a < high)
            {
                bands.add(new int[] {a, b});
            }
        }

        bands.sort((a, b) -> Integer.compare(a[0], b[0]));

        List<int[]> pieces = new ArrayList<>();
        int cursor = low;

        for (int[] band : bands)
        {
            if (band[0] > cursor)
            {
                pieces.add(new int[] {cursor, band[0]});
            }

            cursor = Math.max(cursor, band[1]);
        }

        if (cursor < high)
        {
            pieces.add(new int[] {cursor, high});
        }

        return pieces;
    }

    private static void addColumnNodes(int column, FilmColumnInput input, List<Node> all, Map<String, Node> byId)
    {
        if (input == null || input.commits.isEmpty())
        {
            return;
        }

        List<FilmCommit> sorted = new ArrayList<>(input.commits);

        sorted.sort((a, b) -> Long.compare(b.time, a.time));

        Map<String, Integer> lanes = new HashMap<>();
        String mainBranch = input.branches.containsKey(FilmCommit.BRANCH_MAIN)
            ? FilmCommit.BRANCH_MAIN
            : (input.branches.isEmpty() ? "" : input.branches.keySet().iterator().next());
        int[] side = {0};

        for (FilmCommit commit : sorted)
        {
            Node node = new Node();

            node.filmId = input.filmId;
            node.commit = commit;
            node.column = column;
            node.lane = laneOf(commit, lanes, mainBranch, side);
            node.tip = isTip(input, commit);

            all.add(node);
            byId.put(input.filmId + "/" + commit.id, node);
        }
    }

    private static int laneOf(FilmCommit commit, Map<String, Integer> lanes, String mainBranch, int[] side)
    {
        Integer lane = lanes.get(commit.branch);

        if (lane != null)
        {
            return lane;
        }

        if (commit.branch.equals(mainBranch) || commit.branch.isEmpty() || (mainBranch.isEmpty() && lanes.isEmpty()))
        {
            lane = 0;
        }
        else
        {
            side[0]++;
            lane = (side[0] % 2 == 1) ? (side[0] + 1) / 2 : -(side[0] / 2);
        }

        lanes.put(commit.branch, lane);

        return lane;
    }

    private static boolean isTip(FilmColumnInput input, FilmCommit commit)
    {
        String head = input.branches.get(commit.branch);

        return head != null && head.equals(commit.id);
    }

    private static void resolveParents(List<Node> all, Map<String, Node> byId)
    {
        for (Node node : all)
        {
            for (String parent : node.commit.parents)
            {
                Node target = byId.get(node.filmId + "/" + parent);

                if (target != null)
                {
                    node.parents.add(new int[] {target.row, target.lane});
                }
            }
        }
    }

    private static void markActiveLines(List<FilmColumnInput> columns, List<Node> all)
    {
        Map<String, Set<String>> lines = new HashMap<>();

        for (FilmColumnInput column : columns)
        {
            lines.put(column.filmId, activeIds(column));
        }

        for (Node node : all)
        {
            Set<String> line = lines.get(node.filmId);

            node.active = line == null || line.contains(node.commit.id);
        }
    }

    private static Set<String> activeIds(FilmColumnInput input)
    {
        Map<String, FilmCommit> byId = new HashMap<>();

        for (FilmCommit commit : input.commits)
        {
            byId.put(commit.id, commit);
        }

        String head = input.branches.get(input.currentBranch);

        if (head == null || head.isEmpty())
        {
            head = input.headId;
        }

        Set<String> active = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>();

        if (head != null && !head.isEmpty())
        {
            pending.push(head);
        }

        while (!pending.isEmpty())
        {
            String id = pending.pop();

            if (!active.add(id))
            {
                continue;
            }

            FilmCommit commit = byId.get(id);

            if (commit != null)
            {
                for (String parent : commit.parents)
                {
                    pending.push(parent);
                }
            }
        }

        return active;
    }

    private CommitGraphLayout()
    {}
}
