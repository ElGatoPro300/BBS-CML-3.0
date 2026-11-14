package mchorse.bbs_mod.modifiers.renderlayers;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;

/**
 * An immutable set of render layers: free integers from {@link #MIN} to {@link #MAX} (see the Render layers blueprint).
 * There is no registry; a number is a layer only because someone holds it. Numbers out of range are ignored. Pure Java.
 */
public final class RenderLayerSet
{
    public static final int MIN = 0;
    public static final int MAX = 255;

    public static final RenderLayerSet EMPTY = new RenderLayerSet(new BitSet());
    /** The base form of every form belongs to this set and to nothing else. */
    public static final RenderLayerSet BASE = of(0);

    private final BitSet bits;

    private RenderLayerSet(BitSet bits)
    {
        this.bits = bits;
    }

    public static RenderLayerSet of(int... layers)
    {
        BitSet bits = new BitSet();

        for (int layer : layers)
        {
            if (isValid(layer))
            {
                bits.set(layer);
            }
        }

        return bits.isEmpty() ? EMPTY : new RenderLayerSet(bits);
    }

    public static RenderLayerSet of(Iterable<Integer> layers)
    {
        BitSet bits = new BitSet();

        for (Integer layer : layers)
        {
            if (layer != null && isValid(layer))
            {
                bits.set(layer);
            }
        }

        return bits.isEmpty() ? EMPTY : new RenderLayerSet(bits);
    }

    public static boolean isValid(int layer)
    {
        return layer >= MIN && layer <= MAX;
    }

    public boolean contains(int layer)
    {
        return isValid(layer) && this.bits.get(layer);
    }

    public boolean isEmpty()
    {
        return this.bits.isEmpty();
    }

    public int size()
    {
        return this.bits.cardinality();
    }

    /** @return whether the two sets have at least one layer in common */
    public boolean intersects(RenderLayerSet other)
    {
        return this.bits.intersects(other.bits);
    }

    /** @return this set with the layer added (the same set when it is already in or out of range) */
    public RenderLayerSet with(int layer)
    {
        if (!isValid(layer) || this.bits.get(layer))
        {
            return this;
        }

        BitSet copy = (BitSet) this.bits.clone();

        copy.set(layer);

        return new RenderLayerSet(copy);
    }

    /** @return this set without the layer (the same set when it was not in it) */
    public RenderLayerSet without(int layer)
    {
        if (!this.contains(layer))
        {
            return this;
        }

        BitSet copy = (BitSet) this.bits.clone();

        copy.clear(layer);

        return copy.isEmpty() ? EMPTY : new RenderLayerSet(copy);
    }

    /** @return the layers of this set that are not in the other one */
    public RenderLayerSet minus(RenderLayerSet other)
    {
        BitSet copy = (BitSet) this.bits.clone();

        copy.andNot(other.bits);

        return copy.isEmpty() ? EMPTY : new RenderLayerSet(copy);
    }

    /** @return the layers in ascending order */
    public List<Integer> toList()
    {
        List<Integer> layers = new ArrayList<>();

        for (int layer = this.bits.nextSetBit(0); layer >= 0; layer = this.bits.nextSetBit(layer + 1))
        {
            layers.add(layer);
        }

        return Collections.unmodifiableList(layers);
    }

    @Override
    public boolean equals(Object object)
    {
        return this == object || (object instanceof RenderLayerSet set && this.bits.equals(set.bits));
    }

    @Override
    public int hashCode()
    {
        return this.bits.hashCode();
    }

    @Override
    public String toString()
    {
        return this.toList().toString();
    }
}
