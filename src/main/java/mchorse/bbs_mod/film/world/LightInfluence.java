package mchorse.bbs_mod.film.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds what shapes the look of the visible blocks without being seen: the emitters whose light reaches them, and the
 * opaque blocks that shade them. Light follows the game's rule in its simple form: a source of level L lights its
 * neighbours with L-1, and so on, through every block that is not opaque (an opaque block stops it). Water, leaves
 * and the like, which in the game dim light faster, are treated as plain see-through blocks: the reach found here
 * can be a little longer than the game's, never shorter.
 */
public final class LightInfluence
{
    /* Cells with a light level that are followed before giving up. */
    public static final int CELL_BUDGET = 6_000_000;
    /* Emitter and visible block pairs tested for a shadow before giving up. */
    public static final long PAIR_BUDGET = 20_000_000L;

    private static final int[][] DIRECTIONS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private LightInfluence()
    {}

    /**
     * @param lightSources emitters that light a visible block and are not visible themselves, with the distance to the
     *                     nearest block they light
     * @param occluders    opaque blocks that are neither visible nor emitters, with their distance (the height above the
     *                     visible block for the sky column, the distance to the light for a wall between)
     * @param incomplete   a budget ran out: the sets can miss blocks
     */
    public record Found(PackedBlockSet lightSources, PackedBlockSet occluders, boolean incomplete)
    {}

    public static Found find(BlockSnapshot snapshot, PackedBlockSet visible, int radius, boolean sources, boolean occluders)
    {
        PackedBlockSet lightSources = new PackedBlockSet();
        PackedBlockSet shade = new PackedBlockSet();
        boolean incomplete = false;
        long[] visibleKeys = visible.keys();
        PackedBlockSet lighting = new PackedBlockSet();

        if (sources)
        {
            incomplete = lightEmitters(snapshot, visible, visibleKeys, radius, lighting);

            for (long key : lighting.keys())
            {
                if (!visible.contains(key))
                {
                    lightSources.add(key, lighting.distance(key));
                }
            }
        }

        if (occluders)
        {
            skyColumns(snapshot, visible, visibleKeys, lighting, shade);

            if (sources)
            {
                incomplete |= shadows(snapshot, visible, visibleKeys, lighting, radius, shade);
            }
        }

        return new Found(lightSources, shade, incomplete);
    }

    /** Flood fill from every emitter near the visible blocks; fills {@code lighting} with the ones that reach one. */
    private static boolean lightEmitters(BlockSnapshot snapshot, PackedBlockSet visible, long[] visibleKeys, int radius, PackedBlockSet lighting)
    {
        int dilation = (radius + 15) / 16;
        Set<Long> interest = new HashSet<>();
        Set<Long> base = new HashSet<>();

        for (long key : visibleKeys)
        {
            base.add(PackedBlockSet.pack(PackedBlockSet.unpackX(key) >> 4, PackedBlockSet.unpackY(key) >> 4, PackedBlockSet.unpackZ(key) >> 4));
        }

        for (long section : base)
        {
            int sx = PackedBlockSet.unpackX(section);
            int sy = PackedBlockSet.unpackY(section);
            int sz = PackedBlockSet.unpackZ(section);

            for (int dy = -dilation; dy <= dilation; dy++)
            {
                for (int dz = -dilation; dz <= dilation; dz++)
                {
                    for (int dx = -dilation; dx <= dilation; dx++)
                    {
                        interest.add(PackedBlockSet.pack(sx + dx, sy + dy, sz + dz));
                    }
                }
            }
        }

        List<Long> emitters = new ArrayList<>();

        for (long section : interest)
        {
            snapshot.forEachEmitter(PackedBlockSet.unpackX(section), PackedBlockSet.unpackY(section), PackedBlockSet.unpackZ(section), emitters::add);
        }

        if (emitters.isEmpty())
        {
            return false;
        }

        LongIntMap levels = new LongIntMap();
        long[][] buckets = new long[16][256];
        int[] counts = new int[16];

        for (int i = 0; i < emitters.size(); i++)
        {
            long key = emitters.get(i);
            int level = Math.min(radius, snapshot.luminance(snapshot.stateAt(PackedBlockSet.unpackX(key), PackedBlockSet.unpackY(key), PackedBlockSet.unpackZ(key))));

            if (level > (levels.get(key) & 15))
            {
                levels.put(key, level | (i << 4));
                buckets[level] = push(buckets[level], counts, level, key);
            }
        }

        boolean incomplete = false;

        for (int level = 15; level >= 2 && !incomplete; level--)
        {
            for (int n = 0; n < counts[level]; n++)
            {
                long cell = buckets[level][n];
                int value = levels.get(cell);

                if ((value & 15) != level)
                {
                    continue;
                }

                for (int[] d : DIRECTIONS)
                {
                    int x = PackedBlockSet.unpackX(cell) + d[0];
                    int y = PackedBlockSet.unpackY(cell) + d[1];
                    int z = PackedBlockSet.unpackZ(cell) + d[2];
                    int state = snapshot.stateAt(x, y, z);

                    if (state == BlockSnapshot.UNLOADED || snapshot.isOpaque(state))
                    {
                        continue;
                    }

                    long next = PackedBlockSet.pack(x, y, z);

                    if ((levels.get(next) & 15) < level - 1)
                    {
                        levels.put(next, (level - 1) | (value & ~15));
                        buckets[level - 1] = push(buckets[level - 1], counts, level - 1, next);
                    }
                }

                if (levels.size() > CELL_BUDGET)
                {
                    incomplete = true;

                    break;
                }
            }
        }

        for (long key : visibleKeys)
        {
            int x = PackedBlockSet.unpackX(key);
            int y = PackedBlockSet.unpackY(key);
            int z = PackedBlockSet.unpackZ(key);

            /* The block itself when see-through, and the cells on its faces */
            for (int i = -1; i < 6; i++)
            {
                int cx = i < 0 ? x : x + DIRECTIONS[i][0];
                int cy = i < 0 ? y : y + DIRECTIONS[i][1];
                int cz = i < 0 ? z : z + DIRECTIONS[i][2];
                int value = levels.get(PackedBlockSet.pack(cx, cy, cz));

                if (value == 0 || (i < 0 && snapshot.isOpaque(snapshot.stateAt(cx, cy, cz))))
                {
                    continue;
                }

                long source = emitters.get(value >>> 4);

                lighting.add(source, (float) distance(source, key));
            }
        }

        return incomplete;
    }

    private static long[] push(long[] bucket, int[] counts, int level, long key)
    {
        if (counts[level] == bucket.length)
        {
            bucket = Arrays.copyOf(bucket, bucket.length * 2);
        }

        bucket[counts[level]++] = key;

        return bucket;
    }

    /** The opaque blocks above each visible one, up to the end of what was captured (the sky). */
    private static void skyColumns(BlockSnapshot snapshot, PackedBlockSet visible, long[] visibleKeys, PackedBlockSet lighting, PackedBlockSet shade)
    {
        Map<Long, Integer> lowest = new HashMap<>();

        for (long key : visibleKeys)
        {
            lowest.merge(PackedBlockSet.pack(PackedBlockSet.unpackX(key), 0, PackedBlockSet.unpackZ(key)), PackedBlockSet.unpackY(key), Math::min);
        }

        for (Map.Entry<Long, Integer> column : lowest.entrySet())
        {
            int x = PackedBlockSet.unpackX(column.getKey());
            int z = PackedBlockSet.unpackZ(column.getKey());

            for (int y = column.getValue() + 1; y < 2047; y++)
            {
                int state = snapshot.stateAt(x, y, z);

                if (state == BlockSnapshot.UNLOADED)
                {
                    break;
                }

                long key = PackedBlockSet.pack(x, y, z);

                if (snapshot.isOpaque(state) && !visible.contains(key) && !lighting.contains(key))
                {
                    shade.add(key, y - column.getValue());
                }
            }
        }
    }

    /** For each emitter that lights something, the first opaque block on the straight line to every visible block in its reach. */
    private static boolean shadows(BlockSnapshot snapshot, PackedBlockSet visible, long[] visibleKeys, PackedBlockSet lighting, int radius, PackedBlockSet shade)
    {
        Map<Long, List<Long>> bySection = new HashMap<>();

        for (long key : visibleKeys)
        {
            bySection.computeIfAbsent(PackedBlockSet.pack(PackedBlockSet.unpackX(key) >> 4, PackedBlockSet.unpackY(key) >> 4, PackedBlockSet.unpackZ(key) >> 4), (k) -> new ArrayList<>()).add(key);
        }

        long pairs = 0;

        for (long emitter : lighting.keys())
        {
            int reach = Math.min(radius, snapshot.luminance(snapshot.stateAt(PackedBlockSet.unpackX(emitter), PackedBlockSet.unpackY(emitter), PackedBlockSet.unpackZ(emitter))));
            int span = reach / 16 + 1;
            int sx = PackedBlockSet.unpackX(emitter) >> 4;
            int sy = PackedBlockSet.unpackY(emitter) >> 4;
            int sz = PackedBlockSet.unpackZ(emitter) >> 4;

            for (int dy = -span; dy <= span; dy++)
            {
                for (int dz = -span; dz <= span; dz++)
                {
                    for (int dx = -span; dx <= span; dx++)
                    {
                        List<Long> targets = bySection.get(PackedBlockSet.pack(sx + dx, sy + dy, sz + dz));

                        if (targets == null)
                        {
                            continue;
                        }

                        for (long target : targets)
                        {
                            double distance = distance(emitter, target);

                            if (distance > reach)
                            {
                                continue;
                            }

                            if (++pairs > PAIR_BUDGET)
                            {
                                return true;
                            }

                            long blocker = firstOpaque(snapshot, emitter, target);

                            if (blocker != Long.MIN_VALUE && !visible.contains(blocker) && !lighting.contains(blocker))
                            {
                                shade.add(blocker, (float) distance);
                            }
                        }
                    }
                }
            }
        }

        return false;
    }

    private static double distance(long a, long b)
    {
        double dx = PackedBlockSet.unpackX(a) - PackedBlockSet.unpackX(b);
        double dy = PackedBlockSet.unpackY(a) - PackedBlockSet.unpackY(b);
        double dz = PackedBlockSet.unpackZ(a) - PackedBlockSet.unpackZ(b);

        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Voxel walk between the centers of two blocks; the first opaque cell strictly between them, or MIN_VALUE. */
    static long firstOpaque(BlockSnapshot snapshot, long from, long to)
    {
        int tx = PackedBlockSet.unpackX(to);
        int ty = PackedBlockSet.unpackY(to);
        int tz = PackedBlockSet.unpackZ(to);
        double ox = PackedBlockSet.unpackX(from) + 0.5;
        double oy = PackedBlockSet.unpackY(from) + 0.5;
        double oz = PackedBlockSet.unpackZ(from) + 0.5;
        double dx = tx + 0.5 - ox;
        double dy = ty + 0.5 - oy;
        double dz = tz + 0.5 - oz;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (length < 1e-9)
        {
            return Long.MIN_VALUE;
        }

        dx /= length;
        dy /= length;
        dz /= length;

        int x = PackedBlockSet.unpackX(from);
        int y = PackedBlockSet.unpackY(from);
        int z = PackedBlockSet.unpackZ(from);
        int stepX = dx > 0 ? 1 : -1;
        int stepY = dy > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;
        double nextX = dx == 0 ? Double.MAX_VALUE : ((dx > 0 ? x + 1 - ox : ox - x) / Math.abs(dx));
        double nextY = dy == 0 ? Double.MAX_VALUE : ((dy > 0 ? y + 1 - oy : oy - y) / Math.abs(dy));
        double nextZ = dz == 0 ? Double.MAX_VALUE : ((dz > 0 ? z + 1 - oz : oz - z) / Math.abs(dz));
        double deltaX = dx == 0 ? Double.MAX_VALUE : 1 / Math.abs(dx);
        double deltaY = dy == 0 ? Double.MAX_VALUE : 1 / Math.abs(dy);
        double deltaZ = dz == 0 ? Double.MAX_VALUE : 1 / Math.abs(dz);

        for (int guard = 0; guard < 128; guard++)
        {
            if (nextX <= nextY && nextX <= nextZ)
            {
                nextX += deltaX;
                x += stepX;
            }
            else if (nextY <= nextZ)
            {
                nextY += deltaY;
                y += stepY;
            }
            else
            {
                nextZ += deltaZ;
                z += stepZ;
            }

            if (x == tx && y == ty && z == tz)
            {
                return Long.MIN_VALUE;
            }

            if (snapshot.isOpaque(snapshot.stateAt(x, y, z)))
            {
                return PackedBlockSet.pack(x, y, z);
            }
        }

        return Long.MIN_VALUE;
    }
}
