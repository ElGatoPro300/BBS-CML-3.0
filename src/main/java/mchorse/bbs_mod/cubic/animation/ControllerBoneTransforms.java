package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.animation.controller.ControllerLayerMixer;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Model-space joint transforms for controller queries and entity-relative channels. */
public final class ControllerBoneTransforms
{
    /** By its matrix: the version of JOML in the game loses a part of a turn close to 90 degrees when it reads it from a quaternion. */
    public static Vector3f eulerZYX(Quaternionf rotation)
    {
        return new Matrix3f().rotation(rotation).getEulerAnglesZYX(new Vector3f());
    }

    public static void resolveEntityRotations(Map<String, RigBone> bones, Map<String, float[]> pose, Map<String, Float> weights)
    {
        Set<String> resolved = new HashSet<>();
        for (String name : weights.keySet()) resolveEntityRotation(bones.get(name), pose, weights, resolved);
    }

    private static void resolveEntityRotation(RigBone bone, Map<String, float[]> pose, Map<String, Float> weights, Set<String> resolved)
    {
        if (bone == null || !resolved.add(bone.getBoneName())) return;
        resolveEntityRotation(bone.getParentBone(), pose, weights, resolved);
        float weight = Math.min(1F, weights.getOrDefault(bone.getBoneName(), 0F));
        float[] channels = pose.get(bone.getBoneName());
        if (weight <= 0F || channels == null) return;
        float[] local = channels.clone();
        entityRotation(bone, pose, local);
        for (int i = 3; i < 6; i++) channels[i] += (local[i] - channels[i]) * weight;
    }

    public static Matrix4f currentMatrix(RigBone bone)
    {
        if (bone == null) return new Matrix4f();
        RigBone parent = bone.getParentBone();
        Vector3f offset = new Vector3f(bone.getBoneTransform().translate);
        if (parent != null && bone instanceof ModelGroup) offset.sub(origin(parent));
        return currentMatrix(parent).translate(offset).rotate(bone.evaluatedRotation()).mul(scale(bone, bone.getBoneTransform().scale));
    }

    public static Vector3f origin(RigBone bone)
    {
        return bone instanceof ModelGroup ? new Vector3f(((ModelGroup) bone).initial.pivot) : new Vector3f(bone.getRestTranslation());
    }

    public static Matrix4f matrix(RigBone bone, Map<String, float[]> pose)
    {
        if (bone == null) return new Matrix4f();
        RigBone parent = bone.getParentBone();
        Matrix4f matrix = matrix(parent, pose);
        Vector3f offset = origin(bone);
        if (parent != null && bone instanceof ModelGroup) offset.sub(origin(parent));
        float[] value = pose.getOrDefault(bone.getBoneName(), ControllerLayerMixer.identity());
        Vector3f rotation = new Vector3f();
        if (bone instanceof ModelGroup) rotation.set(((ModelGroup) bone).initial.rotate);
        else if (!bone.isRotationInDegrees()) rotation.mul((float) (180D / Math.PI));
        float radians = (float) (Math.PI / 180D);
        return matrix.translate(offset.x + value[0], offset.y + value[1], offset.z + value[2])
            .rotateZYX((rotation.z + value[5]) * radians, (rotation.y - value[4]) * radians, (rotation.x - value[3]) * radians)
            .mul(scale(bone, new Vector3f(value[6], value[7], value[8])));
    }

    private static Matrix4f scale(RigBone bone, Vector3f scale)
    {
        return bone instanceof ModelGroup group ? new Matrix4f(group.createScale(scale)) : new Matrix4f().scale(scale);
    }

    public static void entityRotation(RigBone bone, Map<String, float[]> pose, float[] channels)
    {
        Quaternionf parent = matrix(bone.getParentBone(), pose).getUnnormalizedRotation(new Quaternionf());
        float radians = (float) (Math.PI / 180D);
        Quaternionf target = new Quaternionf().rotationZYX(channels[5] * radians, -channels[4] * radians, -channels[3] * radians);
        Vector3f local = eulerZYX(parent.invert().mul(target)).div(radians);
        channels[3] = -local.x;
        channels[4] = -local.y;
        channels[5] = local.z;
    }
}
