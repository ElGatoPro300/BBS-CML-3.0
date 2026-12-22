package mchorse.bbs_mod.film.world;

import java.util.Arrays;

/** Open addressing map from long to int; a missing key reads as 0, so stored values must not be 0. */
public final class LongIntMap
{
    private static final long EMPTY = Long.MIN_VALUE;

    private long[] keys = new long[1024];
    private int[] values = new int[1024];
    private int size;

    public LongIntMap()
    {
        Arrays.fill(this.keys, EMPTY);
    }

    public int size()
    {
        return this.size;
    }

    public int get(long key)
    {
        int index = this.find(key);

        return this.keys[index] == key ? this.values[index] : 0;
    }

    public void put(long key, int value)
    {
        int index = this.find(key);

        if (this.keys[index] != key)
        {
            this.keys[index] = key;
            this.size += 1;

            if (this.size * 2 > this.keys.length)
            {
                this.values[index] = value;
                this.grow();

                return;
            }
        }

        this.values[index] = value;
    }

    private int find(long key)
    {
        int mask = this.keys.length - 1;
        long mixed = key ^ (key >>> 33);

        mixed *= 0xFF51AFD7ED558CCDL;
        mixed ^= mixed >>> 33;

        int index = (int) (mixed & mask);

        while (this.keys[index] != EMPTY && this.keys[index] != key)
        {
            index = (index + 1) & mask;
        }

        return index;
    }

    private void grow()
    {
        long[] oldKeys = this.keys;
        int[] oldValues = this.values;

        this.keys = new long[oldKeys.length * 2];
        this.values = new int[oldKeys.length * 2];
        Arrays.fill(this.keys, EMPTY);

        for (int i = 0; i < oldKeys.length; i++)
        {
            if (oldKeys[i] != EMPTY)
            {
                int index = this.find(oldKeys[i]);

                this.keys[index] = oldKeys[i];
                this.values[index] = oldValues[i];
            }
        }
    }
}
