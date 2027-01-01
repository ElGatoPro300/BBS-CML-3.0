package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where a bone ends. Only where each one starts is in a model, so the last one of a chain has to be measured. */
public final class BoneTail
{
    private static final float PIXELS = 16F;
    /** What is closer to the pivot than this is in the middle of the bone, and does not tell where it goes. */
    private static final float CENTERED = 0.5F / PIXELS;
    /** Of a bone that nothing tells how long it is. */
    private static final float DEFAULT = 0.25F;

    private BoneTail()
    {}

    /** @return from where the bone starts to where it ends, in its own axes and in blocks, without the scale of the pose */
    public static Vector3f get(IModel model, RigBone bone)
    {
        Vector3f child = getChild(model, bone);

        if (child != null)
        {
            return child;
        }

        if (bone instanceof ModelGroup group)
        {
            Vector3f end = getEnd(group);

            return end == null ? goOn(group) : end;
        }

        /* A skinned bone goes along its own axis, and is taken to be as long as the one above */
        float length = bone.getParentBone() == null ? 0F : ((BOBJBone) bone).relBoneMat.getTranslation(new Vector3f()).length();

        return new Vector3f(0F, length < CENTERED ? DEFAULT : length, 0F);
    }

    /** The same in the axes of what is attached to the bone, which is turned around with it in the models that look back. */
    public static Vector3f getAttached(IModel model, RigBone bone)
    {
        return BoneConstraintApplier.getFacing(model).conjugate().transform(get(model, bone));
    }

    /**
     * The same as it is posed: with the scale of the bone and of the ones above, in the axes the model is posed in.
     *
     * @param frame where the bone is
     */
    public static Vector3f getPosed(IModel model, RigBone bone, PivotFrame frame)
    {
        return frame.worldRotation().transform(get(model, bone).mul(frame.scale()).mul(bone.getBoneTransform().scale));
    }

    /** With only one bone after it, it ends where that one starts. */
    private static Vector3f getChild(IModel model, RigBone bone)
    {
        Vector3f found = null;

        for (String id : model.getDirectChildrenKeys(bone.getBoneName()))
        {
            RigBone child = model.getBone(id);

            if (child == null || child instanceof ModelGroup group && group.limbPart)
            {
                continue;
            }

            if (found != null)
            {
                return null;
            }

            found = child instanceof BOBJBone skinned
                ? skinned.relBoneMat.getTranslation(new Vector3f())
                : ((ModelGroup) child).initial.pivot.sub(((ModelGroup) bone).initial.pivot, new Vector3f()).div(PIXELS);
        }

        return found == null || found.length() < CENTERED ? null : found;
    }

    /** The far side of what it draws, on the axis that it goes along. */
    private static Vector3f getEnd(ModelGroup group)
    {
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

        for (ModelCube cube : group.cubes)
        {
            min.min(cube.origin);
            max.max(new Vector3f(cube.origin).add(cube.size));
        }

        for (ModelMesh mesh : group.meshes)
        {
            for (Vector3f vertex : mesh.baseData.vertices)
            {
                Vector3f place = new Vector3f(mesh.origin).add(vertex);

                min.min(place);
                max.max(place);
            }
        }

        if (!min.isFinite() || !max.isFinite())
        {
            return null;
        }

        min.sub(group.initial.pivot).div(PIXELS);
        max.sub(group.initial.pivot).div(PIXELS);

        Vector3f middle = new Vector3f(min).add(max).mul(0.5F);
        int axis = middle.maxComponent();

        if (Math.abs(middle.get(axis)) < CENTERED)
        {
            return null;
        }

        return new Vector3f().setComponent(axis, middle.get(axis) > 0F ? max.get(axis) : min.get(axis));
    }

    /** As long as the bone above, and the same way. */
    private static Vector3f goOn(ModelGroup group)
    {
        Vector3f way = group.parent == null ? new Vector3f() : new Vector3f(group.initial.pivot).sub(group.parent.initial.pivot).div(PIXELS);

        if (way.length() < CENTERED)
        {
            return new Vector3f(0F, -DEFAULT, 0F);
        }

        return group.initial.createRotationDegrees().conjugate(new Quaternionf()).transform(way);
    }
}
