package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where the bones of a model are before anything poses them. */
public final class RestFrames
{
    private static final float PIXELS = 16F;

    private RestFrames()
    {}

    /** The place of the pivot of a bone and the axes it is moved in, as {@code PivotFrame} has them for the posed bone. */
    public static Matrix4f get(RigBone bone)
    {
        return bone instanceof ModelGroup group ? group.createRestMatrix() : new Matrix4f(((BOBJBone) bone).boneMat);
    }

    /** What the pose moves a bone by, in blocks and in the axes it has before it is turned. */
    public static Vector3f getMoved(RigBone bone)
    {
        Vector3f translate = bone.getBoneTransform().translate;

        if (bone instanceof ModelGroup group)
        {
            return new Vector3f(translate).sub(group.initial.translate).mul(-1F / PIXELS, 1F / PIXELS, 1F / PIXELS);
        }

        return new Vector3f(translate);
    }

    /** How many times bigger than at rest the pose makes a bone. */
    public static Vector3f getGrown(RigBone bone)
    {
        Vector3f scale = new Vector3f(bone.getBoneTransform().scale);

        if (bone instanceof ModelGroup group)
        {
            Vector3f rest = group.initial.scale;

            scale.set(divide(scale.x, rest.x), divide(scale.y, rest.y), divide(scale.z, rest.z));
        }

        return scale;
    }

    private static float divide(float value, float rest)
    {
        return rest == 0F ? value : value / rest;
    }

    /** The turn a bone has by itself. */
    public static Quaternionf getRotation(RigBone bone)
    {
        return bone instanceof ModelGroup group ? group.initial.createRotationDegrees() : new Quaternionf();
    }
}
