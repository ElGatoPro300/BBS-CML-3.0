package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure domain clip matching across two serialized film snapshots using the 3-pass rule
 * (type + title, type + layer + tick tolerance, and LCS over remaining clips).
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmClipMatcher
{
    public static final int TICK_TOLERANCE = 2;

    public static List<int[]> matchClips(List<MapType> oldClips, List<MapType> newClips)
    {
        List<int[]> pairs = new ArrayList<>();
        boolean[] usedOld = new boolean[oldClips.size()];
        boolean[] usedNew = new boolean[newClips.size()];

        matchByIdentity(oldClips, newClips, usedOld, usedNew, pairs);
        matchByProximity(oldClips, newClips, usedOld, usedNew, pairs);
        matchByLcs(oldClips, newClips, usedOld, usedNew, pairs);

        return pairs;
    }

    public static List<MapType> maps(ListType list)
    {
        List<MapType> out = new ArrayList<>();

        for (BaseType entry : list)
        {
            if (entry.isMap())
            {
                out.add(entry.asMap());
            }
        }

        return out;
    }

    private static void matchByIdentity(List<MapType> oldClips, List<MapType> newClips, boolean[] usedOld, boolean[] usedNew, List<int[]> pairs)
    {
        for (int i = 0; i < oldClips.size(); i++)
        {
            for (int j = 0; j < newClips.size(); j++)
            {
                if (!usedNew[j] && sameIdentity(oldClips.get(i), newClips.get(j)))
                {
                    pairs.add(new int[] {i, j});
                    usedOld[i] = true;
                    usedNew[j] = true;

                    break;
                }
            }
        }
    }

    private static void matchByProximity(List<MapType> oldClips, List<MapType> newClips, boolean[] usedOld, boolean[] usedNew, List<int[]> pairs)
    {
        for (int i = 0; i < oldClips.size(); i++)
        {
            if (usedOld[i])
            {
                continue;
            }

            MapType old = oldClips.get(i);
            int best = -1;
            float bestDelta = Float.MAX_VALUE;

            for (int j = 0; j < newClips.size(); j++)
            {
                if (usedNew[j])
                {
                    continue;
                }

                MapType now = newClips.get(j);

                if (!old.getString("type").equals(now.getString("type")) || old.getInt("layer") != now.getInt("layer"))
                {
                    continue;
                }

                float delta = Math.abs(old.getFloat("tick") - now.getFloat("tick"));

                if (delta <= TICK_TOLERANCE && delta < bestDelta)
                {
                    best = j;
                    bestDelta = delta;
                }
            }

            if (best >= 0)
            {
                pairs.add(new int[] {i, best});
                usedOld[i] = true;
                usedNew[best] = true;
            }
        }
    }

    private static void matchByLcs(List<MapType> oldClips, List<MapType> newClips, boolean[] usedOld, boolean[] usedNew, List<int[]> pairs)
    {
        List<Integer> oldLeft = new ArrayList<>();
        List<Integer> newLeft = new ArrayList<>();

        for (int i = 0; i < oldClips.size(); i++)
        {
            if (!usedOld[i])
            {
                oldLeft.add(i);
            }
        }

        for (int j = 0; j < newClips.size(); j++)
        {
            if (!usedNew[j])
            {
                newLeft.add(j);
            }
        }

        pairs.addAll(lcsPairs(oldClips, newClips, oldLeft, newLeft));
    }

    private static boolean sameIdentity(MapType a, MapType b)
    {
        return a.getString("type").equals(b.getString("type")) && a.getString("title").equals(b.getString("title"));
    }

    private static List<int[]> lcsPairs(List<MapType> oldClips, List<MapType> newClips, List<Integer> oldLeft, List<Integer> newLeft)
    {
        int n = oldLeft.size();
        int m = newLeft.size();
        int[][] table = new int[n + 1][m + 1];

        for (int i = n - 1; i >= 0; i--)
        {
            for (int j = m - 1; j >= 0; j--)
            {
                if (sameIdentity(oldClips.get(oldLeft.get(i)), newClips.get(newLeft.get(j))))
                {
                    table[i][j] = table[i + 1][j + 1] + 1;
                }
                else
                {
                    table[i][j] = Math.max(table[i + 1][j], table[i][j + 1]);
                }
            }
        }

        List<int[]> pairs = new ArrayList<>();
        int i = 0;
        int j = 0;

        while (i < n && j < m)
        {
            if (sameIdentity(oldClips.get(oldLeft.get(i)), newClips.get(newLeft.get(j))))
            {
                pairs.add(new int[] {oldLeft.get(i), newLeft.get(j)});
                i += 1;
                j += 1;
            }
            else if (table[i + 1][j] >= table[i][j + 1])
            {
                i += 1;
            }
            else
            {
                j += 1;
            }
        }

        return pairs;
    }

    private FilmClipMatcher()
    {}
}
