package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Where the bones of a model are before anything poses them. */
public final class RestFrames
{
    private RestFrames()
    {}

    /** The place of the pivot of a bone and the axes it is moved in, as {@code PivotFrame} has them for the posed bone. */
    public static Matrix4f get(RigBone bone)
    {
        return bone instanceof ModelGroup group ? group.createRestMatrix() : new Matrix4f(((BOBJBone) bone).boneMat);
    }

    /** The turn a bone has by itself. */
    public static Quaternionf getRotation(RigBone bone)
    {
        return bone instanceof ModelGroup group ? group.initial.createRotationDegrees() : new Quaternionf();
    }
}
