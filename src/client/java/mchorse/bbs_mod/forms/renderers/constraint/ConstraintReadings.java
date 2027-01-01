package mchorse.bbs_mod.forms.renderers.constraint;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.cubic.ik.BoneTail;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.modifiers.constraint.ConstraintFrame;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.utils.StringUtils;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Reads what a bone or a body part is by itself, from the matrices of the tree it is in. */
public final class ConstraintReadings
{
    private ConstraintReadings()
    {}

    /** @param member a form of the tree, or a bone of one, from the root */
    public static ConstraintReading read(Form root, MatrixCache matrices, String member)
    {
        MatrixCacheEntry entry = matrices.get(member);

        if (root == null || member.isEmpty() || entry.matrix() == null)
        {
            return ConstraintReading.plain();
        }

        Form form = ConstraintMember.findForm(root, member);
        String path = FormUtils.getPath(form);

        if (member.equals(path))
        {
            return new ConstraintReading(new Quaternionf(), measure(getHolder(form, matrices), entry.matrix()));
        }

        IModel model = getModel(form);
        RigBone rig = model == null ? null : model.getBone(getBone(path, member));

        /* The bones of a mob are measured from the ones they hang from */
        return rig == null ? new ConstraintReading(new Quaternionf(), measure(entry.origin(), entry.matrix())) : BoneConstraintApplier.read(model, rig, entry);
    }

    /** From where a bone of a tree starts to where it ends, in the axes of what is attached to it, or {@code null} when it is not a bone of a model. */
    public static Vector3f getTail(Form root, String member)
    {
        Form form = root == null || member.isEmpty() ? null : ConstraintMember.findForm(root, member);
        String path = form == null ? member : FormUtils.getPath(form);
        IModel model = member.equals(path) ? null : getModel(form);
        RigBone bone = model == null ? null : model.getBone(getBone(path, member));

        return bone == null ? null : BoneTail.getAttached(model, bone);
    }

    private static String getBone(String path, String member)
    {
        return path.isEmpty() ? member : member.substring(path.length() + 1);
    }

    private static IModel getModel(Form form)
    {
        return form instanceof ModelForm && FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer && renderer.getModel() != null ? renderer.getModel().model : null;
    }

    private static ConstraintFrame measure(Matrix4f from, Matrix4f matrix)
    {
        return from == null ? null : ConstraintFrame.of(ConstraintPose.of(from)).toLocal(ConstraintPose.of(matrix));
    }

    /** What a body part hangs from: a bone of a model, or the whole form. */
    private static Matrix4f getHolder(Form form, MatrixCache matrices)
    {
        BodyPart part = (BodyPart) form.getParent();
        Form owner = part.getManager().getOwner();
        String path = FormUtils.getPath(owner);
        Matrix4f bone = owner instanceof ModelForm && !part.bone.get().isEmpty() ? matrices.get(StringUtils.combinePaths(path, part.bone.get())).attachment() : null;

        return bone == null ? matrices.get(path).matrix() : bone;
    }
}
