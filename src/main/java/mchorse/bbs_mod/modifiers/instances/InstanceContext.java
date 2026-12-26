package mchorse.bbs_mod.modifiers.instances;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Context of one instance produced by a generator, seen by the modifiers
 * evaluated after it. Instance 0 is the original (Blender Array logic), so
 * {@code count} includes it. Contexts nest: the context of an inner generator
 * keeps its parent, time offsets add up and opacities multiply. Immutable.
 */
public final class InstanceContext
{
    /** No generator above: a single instance, no offset, full opacity. */
    public static final InstanceContext ROOT = new InstanceContext(null, "", 0, 1, 0D, 1D, 0D, Map.of());

    private final InstanceContext parent;
    /** The instance id of the generator it is of; empty when it is not told. */
    private final String generator;
    private final int index;
    private final int count;
    private final double timeOffset;
    private final double alpha;
    private final double life;
    private final Map<String, Double> values;

    private InstanceContext(
        InstanceContext parent,
        String generator,
        int index,
        int count,
        double timeOffset,
        double alpha,
        double life,
        Map<String, Double> values
    )
    {
        this.parent = parent;
        this.generator = generator;
        this.index = index;
        this.count = count;
        this.timeOffset = timeOffset;
        this.alpha = alpha;
        this.life = life;
        this.values = values;
    }

    /** Builder for the instance {@code index} of {@code count} below {@code parent}. */
    public static Builder builder(InstanceContext parent, int index, int count)
    {
        return new Builder(parent == null ? ROOT : parent, index, count);
    }

    public InstanceContext getParent()
    {
        return this.parent;
    }

    /** @return this instance as the one of a generator, by its instance id: itself or one above; {@code null} when that generator is not among them */
    public InstanceContext of(String generator)
    {
        for (InstanceContext at = this; at != null; at = at.parent)
        {
            if (at.generator.equals(generator))
            {
                return at;
            }
        }

        return null;
    }

    /** Number of generators above (0 for {@link #ROOT}). */
    public int getDepth()
    {
        return this.parent == null ? 0 : this.parent.getDepth() + 1;
    }

    /** Index within the innermost generator. */
    public int getIndex()
    {
        return this.index;
    }

    /** Instances of the innermost generator, the original included. */
    public int getCount()
    {
        return this.count;
    }

    /** 0 to 1 over the instances of the innermost generator (0 when alone). */
    public double getT()
    {
        return this.count > 1 ? (double) this.index / (this.count - 1) : 0D;
    }

    /** Ticks this instance lags behind the original, summed over nested generators. */
    public double getTimeOffset()
    {
        return this.timeOffset;
    }

    /**
     * Ticks since this instance appeared, of the innermost generator (0 for the original and for {@link #ROOT}): the age of a
     * Freeze stamp, and for a copy that follows the form the time its own clock has run since it reached the start of the form.
     */
    public double getLife()
    {
        return this.life;
    }

    /** The time this instance represents at {@code tick}. */
    public double copyTime(double tick)
    {
        return tick - this.timeOffset;
    }

    /** Value of an instance variable set by the generator, or {@code fallback}. */
    public double get(String id, double fallback)
    {
        return this.values.getOrDefault(id, fallback);
    }

    public Map<String, Double> getValues()
    {
        return this.values;
    }

    /** Index of every generator, outermost first (empty for {@link #ROOT}). */
    public List<Integer> getPath()
    {
        if (this.parent == null)
        {
            return List.of();
        }

        List<Integer> path = new ArrayList<>(this.parent.getPath());

        path.add(this.index);

        return Collections.unmodifiableList(path);
    }

    public static final class Builder
    {
        private final InstanceContext parent;
        private final int index;
        private final int count;
        private double timeOffset;
        private double alpha = 1D;
        private double life;
        private String generator = "";
        private final Map<String, Double> values = new HashMap<>();

        private Builder(InstanceContext parent, int index, int count)
        {
            this.parent = parent;
            this.index = index;
            this.count = Math.max(1, count);
        }

        public int index()
        {
            return this.index;
        }

        public int count()
        {
            return this.count;
        }

        public double t()
        {
            return this.count > 1 ? (double) this.index / (this.count - 1) : 0D;
        }

        /** The instance id of the generator that makes it. */
        public Builder generator(String id)
        {
            this.generator = id;

            return this;
        }

        /** Ticks this instance lags behind its parent instance. */
        public Builder timeOffset(double ticks)
        {
            this.timeOffset = ticks;

            return this;
        }

        /** Opacity of this instance relative to its parent instance. */
        public Builder alpha(double alpha)
        {
            this.alpha = alpha;

            return this;
        }

        /** Ticks since this instance appeared (not summed over nested generators: the innermost one's own). */
        public Builder life(double ticks)
        {
            this.life = Math.max(0D, ticks);

            return this;
        }

        /** Instance variable (see {@link ExposedVariable.Kind#INSTANCE}). */
        public Builder set(String id, double value)
        {
            this.values.put(id, value);

            return this;
        }

        public InstanceContext build()
        {
            return new InstanceContext(
                this.parent,
                this.generator,
                this.index,
                this.count,
                this.parent.timeOffset + this.timeOffset,
                this.parent.alpha * this.alpha,
                this.life,
                Map.copyOf(this.values)
            );
        }
    }
}
