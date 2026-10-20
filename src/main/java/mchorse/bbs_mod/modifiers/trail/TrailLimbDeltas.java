package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Transform changes of single bones of a Trail copy, by bone name: translation
 * (added), rotation in degrees (added) and scale (multiplied) on top of the
 * bone\'s own pose. Sparse: only bones a rule targets are present. Immutable.
 */
public final class TrailLimbDeltas
{
    public static final TrailLimbDeltas NONE = new TrailLimbDeltas(Map.of());

    /** Translation, rotation and scale of one bone: index = kind * 3 + axis. */
    public record Bone(double[] values)
    {
        public static Bone identity()
        {
            return new Bone(new double[] {0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D});
        }

        public double translate(int axis)
        {
            return this.values[axis];
        }

        public double rotate(int axis)
        {
            return this.values[3 + axis];
        }

        public double scale(int axis)
        {
            return this.values[6 + axis];
        }

        public boolean isIdentity()
        {
            double[] id = identity().values;

            for (int i = 0; i < id.length; i++)
            {
                if (this.values[i] != id[i])
                {
                    return false;
                }
            }

            return true;
        }
    }

    private final Map<String, Bone> bones;

    private TrailLimbDeltas(Map<String, Bone> bones)
    {
        this.bones = bones;
    }

    public Map<String, Bone> bones()
    {
        return this.bones;
    }

    public boolean isEmpty()
    {
        return this.bones.isEmpty();
    }

    /**
     * Reads the per-limb overrides a copy got from the rules of {@code generator}.
     *
     * @param values receives the final value of every variable read, by id (may be {@code null})
     */
    public static TrailLimbDeltas read(ModifierOverrides overrides, String generator, Map<String, Double> values)
    {
        if (overrides == null)
        {
            return NONE;
        }

        Map<String, Bone> bones = new LinkedHashMap<>();

        for (String id : overrides.ids(generator, TrailLimbVariable.PREFIX))
        {
            TrailLimbVariable.Parsed parsed = TrailLimbVariable.parse(id);

            if (parsed == null)
            {
                continue;
            }

            double base = TrailLimbVariable.defaultValue(parsed.kindIndex());
            double value = overrides.apply(generator, id, ValueType.FLOAT, base);

            bones.computeIfAbsent(parsed.bone(), (b) -> Bone.identity()).values()[parsed.kindIndex() * 3 + parsed.axisIndex()] = value;

            if (values != null)
            {
                values.put(id, value);
            }
        }

        bones.values().removeIf(Bone::isIdentity);

        return bones.isEmpty() ? NONE : new TrailLimbDeltas(bones);
    }

    /** Nested Trails: translations and rotations of the same bone add, scales multiply. */
    public static TrailLimbDeltas compose(TrailLimbDeltas outer, TrailLimbDeltas inner)
    {
        if (outer.isEmpty())
        {
            return inner;
        }

        if (inner.isEmpty())
        {
            return outer;
        }

        Map<String, Bone> bones = new LinkedHashMap<>();

        for (Map.Entry<String, Bone> entry : outer.bones.entrySet())
        {
            bones.put(entry.getKey(), new Bone(entry.getValue().values().clone()));
        }

        for (Map.Entry<String, Bone> entry : inner.bones.entrySet())
        {
            Bone target = bones.computeIfAbsent(entry.getKey(), (b) -> Bone.identity());

            for (int i = 0; i < 9; i++)
            {
                if (i < 6)
                {
                    target.values()[i] += entry.getValue().values()[i];
                }
                else
                {
                    target.values()[i] *= entry.getValue().values()[i];
                }
            }
        }

        return new TrailLimbDeltas(bones);
    }
}
