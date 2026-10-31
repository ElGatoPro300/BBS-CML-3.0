package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;

/**
 * The frame of a bone of a mob as the gizmo shows and measures it. The model of a mob has its Y axis down and the entity renderer
 * turns it half a turn around Z, so the frame of a bone has its Y pointing down and its X mirrored: the opposite of the frame of the
 * bone of a model form, where the gizmo draws the same axes. Turning the frame the same half turn gives the gizmo of a mob the
 * orientation of the rest, which is also the one the pose rotation of a mob follows (see MobPoseRenderContext). The matrices of the
 * cache stay as they are: anchors and attached forms are placed with them.
 */
public final class MobBoneFrame
{
    private MobBoneFrame()
    {}

    /**
     * @param root   the root form of the matrix cache
     * @param key    the key of the entry in the cache: the path of a form, or the path of a form and the name of a bone
     * @param matrix the matrix of the entry (not changed)
     * @return the matrix in the frame the gizmo uses, or the matrix itself when the entry is not a bone of a mob
     */
    public static Matrix4f gizmo(Form root, String key, Matrix4f matrix)
    {
        if (matrix == null || root == null || key == null || key.isEmpty())
        {
            return matrix;
        }

        int separator = key.lastIndexOf('/');
        String last = key.substring(separator + 1);
        String owner = separator < 0 ? "" : key.substring(0, separator);

        /* The key of a form ends in the index of a body part: only the bones of a mob have a name */
        if (isIndex(last) || !(FormUtils.getForm(root, owner) instanceof MobForm))
        {
            return matrix;
        }

        return new Matrix4f(matrix).rotateZ(MathUtils.PI);
    }

    private static boolean isIndex(String segment)
    {
        try
        {
            Integer.parseInt(segment);

            return true;
        }
        catch (NumberFormatException e)
        {
            return false;
        }
    }
}
