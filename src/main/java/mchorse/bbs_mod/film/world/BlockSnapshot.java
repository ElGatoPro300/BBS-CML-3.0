package mchorse.bbs_mod.film.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

/**
 * A frozen copy of the blocks of a world, in sections of 16x16x16 with a palette of states. It holds no game
 * types, so it can be filled on the game thread and then scanned on another one.
 */
public final class BlockSnapshot
{
    public static final int UNLOADED = -1;
    public static final int AIR = 0;

    /* Shared by the sections that are loaded and empty. */
    private static final short[] EMPTY_SECTION = new short[4096];

    private final Map<Long, short[]> sections = new HashMap<>();
    private final List<String> names = new ArrayList<>();
    private final List<Boolean> opaque = new ArrayList<>();
    private final List<Integer> luminance = new ArrayList<>();
    private final Map<String, Integer> indices = new HashMap<>();

    public BlockSnapshot()
    {
        this.addState("minecraft:air", false);
    }

    private static long sectionKey(int sx, int sy, int sz)
    {
        return PackedBlockSet.pack(sx, sy, sz);
    }

    /** Index of the state with this name, added when new. Index 0 is always air. */
    public int addState(String name, boolean opaque)
    {
        return this.addState(name, opaque, 0);
    }

    /** @param luminance light the state emits, 0 to 15 */
    public int addState(String name, boolean opaque, int luminance)
    {
        Integer found = this.indices.get(name);

        if (found != null)
        {
            return found;
        }

        this.names.add(name);
        this.opaque.add(opaque);
        this.luminance.add(Math.max(0, Math.min(15, luminance)));
        this.indices.put(name, this.names.size() - 1);

        return this.names.size() - 1;
    }

    /** @param data 4096 palette indices ordered x + z * 16 + y * 256, or null for a loaded section with only air */
    public void putSection(int sx, int sy, int sz, short[] data)
    {
        this.sections.put(sectionKey(sx, sy, sz), data == null ? EMPTY_SECTION : data);
    }

    public boolean hasSection(int sx, int sy, int sz)
    {
        return this.sections.containsKey(sectionKey(sx, sy, sz));
    }

    public int sectionCount()
    {
        return this.sections.size();
    }

    /** Palette index of the block, or {@link #UNLOADED} when its section was not captured. */
    public int stateAt(int x, int y, int z)
    {
        short[] section = this.sections.get(sectionKey(x >> 4, y >> 4, z >> 4));

        if (section == null)
        {
            return UNLOADED;
        }

        return section[(x & 15) + (z & 15) * 16 + (y & 15) * 256];
    }

    public boolean isOpaque(int state)
    {
        return state > 0 && this.opaque.get(state);
    }

    /** Light the state emits (0 for air and for unloaded). */
    public int luminance(int state)
    {
        return state > 0 ? this.luminance.get(state) : 0;
    }

    /** Calls the consumer with the packed position of every light-emitting block of a captured section. */
    public void forEachEmitter(int sx, int sy, int sz, LongConsumer consumer)
    {
        short[] section = this.sections.get(sectionKey(sx, sy, sz));

        if (section == null || section == EMPTY_SECTION)
        {
            return;
        }

        for (int i = 0; i < 4096; i++)
        {
            if (section[i] > 0 && this.luminance.get(section[i]) > 0)
            {
                consumer.accept(PackedBlockSet.pack(sx * 16 + (i & 15), sy * 16 + (i >> 8), sz * 16 + ((i >> 4) & 15)));
            }
        }
    }

    public String stateName(int state)
    {
        return this.names.get(state);
    }

    public int stateCount()
    {
        return this.names.size();
    }
}
