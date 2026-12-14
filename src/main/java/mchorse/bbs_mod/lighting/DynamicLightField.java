package mchorse.bbs_mod.lighting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable, thread-safe spatial index of active 3D dynamic light sources.
 * Indexed by 16x16x16 chunk section coordinates for O(k) lock-free sampling
 * from both render and chunk-builder worker threads.
 */
public final class DynamicLightField
{
    public static final DynamicLightField EMPTY = new DynamicLightField(Collections.emptyList(), Collections.emptyMap());

    /* Margin of 1 block guarantees smooth-lighting boundary neighbors across section edges are included. */
    private static final double SECTION_BORDER_MARGIN = 1D;
    private static final double MERGE_DISTANCE_SQ = 0.15D * 0.15D;
    private static final double DIRTY_POS_EPS_SQ = 0.05D * 0.05D;
    private static final float DIRTY_LUM_EPS = 0.05F;
    private static final float DIRTY_RADIUS_EPS = 0.05F;
    private static final int MAX_SOURCES = 256;

    private final List<DynamicLightSource> sources;
    private final Map<Long, List<DynamicLightSource>> sectionBuckets;

    public static long packSection(int sx, int sy, int sz)
    {
        return (((long) sx & 0x3FFFFFL) << 42)
            | (((long) sz & 0x3FFFFFL) << 20)
            | ((long) sy & 0xFFFFFL);
    }

    public static int unpackSectionX(long key)
    {
        return (int) (key >> 42);
    }

    public static int unpackSectionY(long key)
    {
        return (int) (key << 44 >> 44);
    }

    public static int unpackSectionZ(long key)
    {
        return (int) (key << 22 >> 42);
    }

    public static DynamicLightField build(List<DynamicLightSource> rawSources)
    {
        if (rawSources == null || rawSources.isEmpty())
        {
            return EMPTY;
        }

        List<DynamicLightSource> merged = deduplicate(rawSources);

        if (merged.isEmpty())
        {
            return EMPTY;
        }

        Map<Long, List<DynamicLightSource>> buckets = new HashMap<>();

        for (DynamicLightSource source : merged)
        {
            double reach = source.getEffectiveRadius() + SECTION_BORDER_MARGIN;
            int minSx = blockToSection((int) Math.floor(source.getX() - reach));
            int maxSx = blockToSection((int) Math.floor(source.getX() + reach));
            int minSy = blockToSection((int) Math.floor(source.getY() - reach));
            int maxSy = blockToSection((int) Math.floor(source.getY() + reach));
            int minSz = blockToSection((int) Math.floor(source.getZ() - reach));
            int maxSz = blockToSection((int) Math.floor(source.getZ() + reach));

            for (int sx = minSx; sx <= maxSx; sx++)
            {
                for (int sy = minSy; sy <= maxSy; sy++)
                {
                    for (int sz = minSz; sz <= maxSz; sz++)
                    {
                        long key = packSection(sx, sy, sz);
                        List<DynamicLightSource> list = buckets.computeIfAbsent(key, (k) -> new ArrayList<>(4));

                        list.add(source);
                    }
                }
            }
        }

        Map<Long, List<DynamicLightSource>> immutableBuckets = new HashMap<>(buckets.size());

        for (Map.Entry<Long, List<DynamicLightSource>> entry : buckets.entrySet())
        {
            immutableBuckets.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }

        return new DynamicLightField(Collections.unmodifiableList(merged), Collections.unmodifiableMap(immutableBuckets));
    }

    private static List<DynamicLightSource> deduplicate(List<DynamicLightSource> rawSources)
    {
        List<DynamicLightSource> merged = new ArrayList<>(Math.min(rawSources.size(), MAX_SOURCES));

        for (DynamicLightSource candidate : rawSources)
        {
            if (candidate == null || !candidate.isValid())
            {
                continue;
            }

            boolean replaced = false;

            for (int i = 0; i < merged.size(); i++)
            {
                DynamicLightSource existing = merged.get(i);

                if (existing.isNear(candidate, MERGE_DISTANCE_SQ))
                {
                    float bestLum = Math.max(existing.getLuminance(), candidate.getLuminance());
                    float bestRadius = Math.max(existing.getEffectiveRadius(), candidate.getEffectiveRadius());

                    /* Prefer the brighter or wider configuration at the same spatial point. */
                    if (bestLum > existing.getLuminance() || bestRadius > existing.getEffectiveRadius())
                    {
                        merged.set(i, new DynamicLightSource(
                            candidate.getX(), candidate.getY(), candidate.getZ(),
                            bestLum, bestRadius
                        ));
                    }

                    replaced = true;
                    break;
                }
            }

            if (!replaced)
            {
                if (merged.size() >= MAX_SOURCES)
                {
                    break;
                }

                merged.add(candidate);
            }
        }

        return merged;
    }

    private static int blockToSection(int coord)
    {
        return coord >> 4;
    }

    private static boolean bucketApproximatelyEquals(List<DynamicLightSource> a, List<DynamicLightSource> b)
    {
        if (a == b)
        {
            return true;
        }

        if (a == null || b == null || a.size() != b.size())
        {
            return false;
        }

        int size = a.size();
        boolean[] matched = new boolean[size];

        for (int i = 0; i < size; i++)
        {
            DynamicLightSource srcA = a.get(i);
            boolean found = false;

            for (int j = 0; j < size; j++)
            {
                if (!matched[j] && srcA.approximatelyEquals(b.get(j), DIRTY_POS_EPS_SQ, DIRTY_LUM_EPS, DIRTY_RADIUS_EPS))
                {
                    matched[j] = true;
                    found = true;
                    break;
                }
            }

            if (!found)
            {
                return false;
            }
        }

        return true;
    }

    private DynamicLightField(List<DynamicLightSource> sources, Map<Long, List<DynamicLightSource>> sectionBuckets)
    {
        this.sources = sources;
        this.sectionBuckets = sectionBuckets;
    }

    public boolean isEmpty()
    {
        return this.sources.isEmpty();
    }

    public int getSourceCount()
    {
        return this.sources.size();
    }

    public List<DynamicLightSource> getSources()
    {
        return this.sources;
    }

    public Set<Long> getAffectedSections()
    {
        return this.sectionBuckets.keySet();
    }

    public float sampleBlockLight(double x, double y, double z)
    {
        if (this.sectionBuckets.isEmpty())
        {
            return 0F;
        }

        int sx = blockToSection((int) Math.floor(x));
        int sy = blockToSection((int) Math.floor(y));
        int sz = blockToSection((int) Math.floor(z));
        List<DynamicLightSource> bucket = this.sectionBuckets.get(packSection(sx, sy, sz));

        if (bucket == null)
        {
            return 0F;
        }

        float maxLight = 0F;

        for (int i = 0, len = bucket.size(); i < len; i++)
        {
            float light = bucket.get(i).sampleAt(x, y, z);

            if (light > maxLight)
            {
                maxLight = light;

                if (maxLight >= DynamicLightSource.MAX_LUMINANCE)
                {
                    return DynamicLightSource.MAX_LUMINANCE;
                }
            }
        }

        return maxLight;
    }

    public int sampleBlockLightInt(int bx, int by, int bz)
    {
        float light = this.sampleBlockLight(bx + 0.5D, by + 0.5D, bz + 0.5D);

        return light <= 0F ? 0 : Math.min(15, Math.round(light));
    }

    public Set<Long> collectDirtySections(DynamicLightField previous)
    {
        DynamicLightField prev = previous == null ? EMPTY : previous;

        if (this.sectionBuckets.isEmpty() && prev.sectionBuckets.isEmpty())
        {
            return Collections.emptySet();
        }

        Set<Long> dirty = new HashSet<>();

        for (Map.Entry<Long, List<DynamicLightSource>> entry : this.sectionBuckets.entrySet())
        {
            Long key = entry.getKey();
            List<DynamicLightSource> prevBucket = prev.sectionBuckets.get(key);

            if (!bucketApproximatelyEquals(entry.getValue(), prevBucket))
            {
                dirty.add(key);
            }
        }

        for (Long prevKey : prev.sectionBuckets.keySet())
        {
            if (!this.sectionBuckets.containsKey(prevKey))
            {
                dirty.add(prevKey);
            }
        }

        return dirty;
    }
}
