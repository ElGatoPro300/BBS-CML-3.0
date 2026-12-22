package mchorse.bbs_mod.film.world;

import java.util.Arrays;

/** Set of block positions with the smallest distance that saw each one; open addressing, no boxing. */
public final class PackedBlockSet
{
    private static final long EMPTY = Long.MIN_VALUE;

    private long[] keys = new long[1024];
    private float[] distances = new float[1024];
    private int size;

    public PackedBlockSet()
    {
        Arrays.fill(this.keys, EMPTY);
    }

    /** Packs a position; y is limited to 12 bits (-2048..2047), x and z to 26 bits, like the vanilla layout. */
    public static long pack(int x, int y, int z)
    {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (long) ((y + 2048) & 0xFFF);
    }

    public static int unpackX(long key)
    {
        return (int) (key >> 38);
    }

    public static int unpackZ(long key)
    {
        return (int) (key << 26 >> 38);
    }

    public static int unpackY(long key)
    {
        return (int) (key & 0xFFF) - 2048;
    }

    public int size()
    {
        return this.size;
    }

    public boolean contains(long key)
    {
        return this.keys[this.find(key)] == key;
    }

    /** Adds the key, or keeps the nearest distance when it is already there. */
    public void add(long key, float distance)
    {
        int index = this.find(key);

        if (this.keys[index] == key)
        {
            if (distance < this.distances[index])
            {
                this.distances[index] = distance;
            }

            return;
        }

        this.keys[index] = key;
        this.distances[index] = distance;
        this.size += 1;

        if (this.size * 2 > this.keys.length)
        {
            this.grow();
        }
    }

    /** Every key, in no particular order. */
    public long[] keys()
    {
        long[] result = new long[this.size];
        int count = 0;

        for (long key : this.keys)
        {
            if (key != EMPTY)
            {
                result[count++] = key;
            }
        }

        return result;
    }

    /** The distance stored for the key; the key must be in the set. */
    public float distance(long key)
    {
        return this.distances[this.find(key)];
    }

    /** The keys sorted by distance, nearest first (ties by key, so the order is deterministic). */
    public long[] sortedByDistance()
    {
        Long[] boxed = new Long[this.size];
        int count = 0;

        for (int i = 0; i < this.keys.length; i++)
        {
            if (this.keys[i] != EMPTY)
            {
                boxed[count++] = this.keys[i];
            }
        }

        Arrays.sort(boxed, (a, b) ->
        {
            int compare = Float.compare(this.distances[this.find(a)], this.distances[this.find(b)]);

            return compare != 0 ? compare : Long.compare(a, b);
        });

        long[] result = new long[this.size];

        for (int i = 0; i < result.length; i++)
        {
            result[i] = boxed[i];
        }

        return result;
    }

    private int find(long key)
    {
        int mask = this.keys.length - 1;
        int index = (int) (mix(key) & mask);

        while (this.keys[index] != EMPTY && this.keys[index] != key)
        {
            index = (index + 1) & mask;
        }

        return index;
    }

    private void grow()
    {
        long[] oldKeys = this.keys;
        float[] oldDistances = this.distances;

        this.keys = new long[oldKeys.length * 2];
        this.distances = new float[oldKeys.length * 2];
        Arrays.fill(this.keys, EMPTY);

        for (int i = 0; i < oldKeys.length; i++)
        {
            if (oldKeys[i] != EMPTY)
            {
                int index = this.find(oldKeys[i]);

                this.keys[index] = oldKeys[i];
                this.distances[index] = oldDistances[i];
            }
        }
    }

    private static long mix(long key)
    {
        key ^= key >>> 33;
        key *= 0xFF51AFD7ED558CCDL;
        key ^= key >>> 33;

        return key;
    }
}
