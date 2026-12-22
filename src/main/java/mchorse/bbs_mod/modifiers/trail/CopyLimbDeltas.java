package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Transform changes of single bones of a Trail copy, by bone name: translation
 * (added), rotation in degrees (added), scale (multiplied) and bend in degrees
 * (added, only from a pose: the rules have no variable for it) on top of the
 * bone\'s own pose. Sparse: only bones a rule targets are present. Immutable.
 */
public final class CopyLimbDeltas
{
    public static final CopyLimbDeltas NONE = new CopyLimbDeltas(Map.of());

    /** Translation, rotation, scale and bend of one bone: index = kind * 3 + axis. */
    public record Bone(double[] values)
    {
        public static Bone identity()
        {
            return new Bone(new double[] {0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0D, 0D, 0D});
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

        public double bend(int axis)
        {
            return this.values[9 + axis];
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

    private CopyLimbDeltas(Map<String, Bone> bones)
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
     * The deltas a pose of changes stands for: per bone, the translation as it is, the rotation in
     * degrees (a quaternion rotation is read as Euler angles, Z then Y then X) and the scale as a
     * factor. Bones the pose leaves untouched are not in the result. The modifiers after a Trail
     * are walked onto an empty pose and applied to the final pose of the original and every copy
     * with this.
     */
    public static CopyLimbDeltas fromPose(Pose pose)
    {
        if (pose == null || pose.transforms.isEmpty())
        {
            return NONE;
        }

        Map<String, Bone> bones = new LinkedHashMap<>();
        Vector3f euler = new Vector3f();

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            PoseTransform transform = entry.getValue();

            transform.getEulerRotation(euler);

            Bone bone = new Bone(new double[] {
                transform.translate.x, transform.translate.y, transform.translate.z,
                Math.toDegrees(euler.x), Math.toDegrees(euler.y), Math.toDegrees(euler.z),
                transform.scale.x, transform.scale.y, transform.scale.z,
                transform.bend.x, transform.bend.y, transform.bend.z
            });

            if (!bone.isIdentity())
            {
                bones.put(entry.getKey(), bone);
            }
        }

        return bones.isEmpty() ? NONE : new CopyLimbDeltas(bones);
    }

    /**
     * Reads the per-limb overrides a copy got from the rules of {@code generator}.
     *
     * @param values receives the final value of every variable read, by id (may be {@code null})
     */
    public static CopyLimbDeltas read(ModifierOverrides overrides, String generator, Map<String, Double> values)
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

        return bones.isEmpty() ? NONE : new CopyLimbDeltas(bones);
    }

    /**
     * Applies the deltas to the final state of a model's bones (after the
     * animation, the pose, IK and physics, or a baked pose read back), matched
     * by bone name; bones without a delta are untouched. Translation is added
     * to the bone's pose translation (the units of the pose editor, 1/16 of a
     * block), scale is multiplied, and rotation (degrees, Z then Y then X as the
     * renderer applies them) is composed after the bone's own rotation, also
     * when IK or physics replaced it with a solved orientation.
     */
    public void applyTo(Collection<ModelGroup> groups)
    {
        if (this.bones.isEmpty())
        {
            return;
        }

        for (ModelGroup group : groups)
        {
            this.applyTo(group);
        }
    }

    /** Same for the bones of a BOBJ model, whose transform is in the same units as the one of a group. */
    public void applyToBones(Collection<BOBJBone> bones)
    {
        if (this.bones.isEmpty())
        {
            return;
        }

        for (BOBJBone bone : bones)
        {
            this.applyTo(bone);
        }
    }

    private void applyTo(RigBone bone)
    {
        Bone delta = this.bones.get(bone.getBoneName());

        if (delta == null)
        {
            return;
        }

        Transform transform = bone.getBoneTransform();

        transform.translate.add((float) delta.translate(0), (float) delta.translate(1), (float) delta.translate(2));
        transform.scale.mul((float) delta.scale(0), (float) delta.scale(1), (float) delta.scale(2));

        if (delta.rotate(0) != 0D || delta.rotate(1) != 0D || delta.rotate(2) != 0D)
        {
            bone.composeOrient(new Quaternionf()
                .rotateZ((float) Math.toRadians(delta.rotate(2)))
                .rotateY((float) Math.toRadians(delta.rotate(1)))
                .rotateX((float) Math.toRadians(delta.rotate(0))));
        }

        if (bone instanceof ModelGroup group)
        {
            group.bend.add((float) delta.bend(0), (float) delta.bend(1), (float) delta.bend(2));
        }
    }

    /** Nested Trails: translations and rotations of the same bone add, scales multiply. */
    public static CopyLimbDeltas compose(CopyLimbDeltas outer, CopyLimbDeltas inner)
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

            for (int i = 0; i < target.values().length; i++)
            {
                if (i < 6 || i > 8)
                {
                    target.values()[i] += entry.getValue().values()[i];
                }
                else
                {
                    target.values()[i] *= entry.getValue().values()[i];
                }
            }
        }

        return new CopyLimbDeltas(bones);
    }
}
