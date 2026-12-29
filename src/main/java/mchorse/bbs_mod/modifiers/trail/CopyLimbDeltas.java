package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Transform changes of single bones of a Trail copy, by bone name: translation
 * (added), rotation in degrees (added), scale (multiplied) and bend in degrees
 * (added, only from a pose: the rules have no variable for it) on top of the
 * bone\'s own pose. Sparse: only bones a rule targets are present. The ones of the body
 * parts are apart, by form ({@link #of}); {@link LimbVariableId#SELF} is the base transform of
 * one. Immutable.
 */
public final class CopyLimbDeltas
{
    /** The units of the pose editor in a block. */
    private static final float POSE_UNITS = 16F;

    public static final CopyLimbDeltas NONE = new CopyLimbDeltas(Map.of(), Map.of());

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

        /**
         * The change of the base transform of a form.
         *
         * @param base where the form is on what it hangs from
         * @return what goes after it
         */
        public Matrix4f around(Matrix4f base)
        {
            Matrix4f back = new Matrix4f(base).invert();
            Matrix4f moved = !back.isFinite() ? new Matrix4f()
                : back.translate((float) this.translate(0) / POSE_UNITS, (float) this.translate(1) / POSE_UNITS, (float) this.translate(2) / POSE_UNITS).mul(base);

            return moved.rotateZ((float) Math.toRadians(this.rotate(2)))
                .rotateY((float) Math.toRadians(this.rotate(1)))
                .rotateX((float) Math.toRadians(this.rotate(0)))
                .scale((float) this.scale(0), (float) this.scale(1), (float) this.scale(2));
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
    /** The ones of each body part, by its body-part chain ({@link LimbTarget#childPrefix}). */
    private final Map<String, CopyLimbDeltas> parts;


    private static CopyLimbDeltas make(Map<String, Bone> bones, Map<String, CopyLimbDeltas> parts)
    {
        return bones.isEmpty() && parts.isEmpty() ? NONE : new CopyLimbDeltas(bones, parts);
    }

    private CopyLimbDeltas(Map<String, Bone> bones, Map<String, CopyLimbDeltas> parts)
    {
        this.bones = bones;
        this.parts = parts;
    }

    public Map<String, Bone> bones()
    {
        return this.bones;
    }

    public boolean isEmpty()
    {
        return this.bones.isEmpty() && this.parts.isEmpty();
    }

    /**
     * @param prefix the body-part chain of a form, empty for the one the copy is of
     * @return only the ones of that form
     */
    public CopyLimbDeltas of(String prefix)
    {
        return prefix.isEmpty() ? make(this.bones, Map.of()) : this.parts.getOrDefault(prefix, NONE);
    }

    /** @return the change of the base transform of the form, or {@code null} for none */
    public Bone base()
    {
        return this.bones.get(LimbVariableId.SELF);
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

        return make(bones, Map.of());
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

        Map<String, Map<String, Bone>> forms = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>(overrides.ids(generator, LimbVariableId.LIMB));

        ids.addAll(overrides.ids(generator, LimbVariableId.BODY_PART));

        for (String id : ids)
        {
            TrailLimbVariable.Parsed parsed = TrailLimbVariable.parse(id);

            if (parsed == null)
            {
                continue;
            }

            String prefix = prefixOf(parsed.chain());
            double base = TrailLimbVariable.defaultValue(parsed.kindIndex());
            double value = overrides.apply(generator, id, ValueType.FLOAT, base);

            forms.computeIfAbsent(prefix, (key) -> new LinkedHashMap<>())
                .computeIfAbsent(parsed.bone(), (b) -> Bone.identity()).values()[parsed.kindIndex() * 3 + parsed.axisIndex()] = value;

            if (values != null)
            {
                values.put(id, value);
            }
        }

        return split(forms);
    }

    /**
     * @param limbs target ids of bones, or of the base transform of a body part; an id that is not one is left out
     * @return each of them that many times its size on each of its own axes, around its joint
     */
    public static CopyLimbDeltas scaled(Collection<String> limbs, Vector3d times)
    {
        Map<String, Map<String, Bone>> forms = new LinkedHashMap<>();

        for (String limb : limbs)
        {
            LimbTarget target = LimbTarget.parse(limb);

            if (target != null)
            {
                Bone bone = Bone.identity();

                bone.values()[6] = times.x;
                bone.values()[7] = times.y;
                bone.values()[8] = times.z;
                forms.computeIfAbsent(prefixOf(target.getChain()), (key) -> new LinkedHashMap<>()).put(target.isSelf() ? LimbVariableId.SELF : target.getBone(), bone);
            }
        }

        return split(forms);
    }

    private static String prefixOf(List<String> chain)
    {
        String prefix = "";

        for (String part : chain)
        {
            prefix = LimbTarget.childPrefix(prefix, part);
        }

        return prefix;
    }

    /** @param forms the bones of each form, by its body-part chain */
    private static CopyLimbDeltas split(Map<String, Map<String, Bone>> forms)
    {
        Map<String, CopyLimbDeltas> parts = new LinkedHashMap<>();

        forms.values().forEach((bones) -> bones.values().removeIf(Bone::isIdentity));
        forms.values().removeIf(Map::isEmpty);
        forms.forEach((prefix, bones) ->
        {
            if (!prefix.isEmpty())
            {
                parts.put(prefix, make(bones, Map.of()));
            }
        });

        return make(forms.getOrDefault("", Map.of()), parts);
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

        Map<String, CopyLimbDeltas> parts = new LinkedHashMap<>(outer.parts);

        inner.parts.forEach((prefix, deltas) -> parts.merge(prefix, deltas, CopyLimbDeltas::compose));

        return make(bones, parts);
    }
}
