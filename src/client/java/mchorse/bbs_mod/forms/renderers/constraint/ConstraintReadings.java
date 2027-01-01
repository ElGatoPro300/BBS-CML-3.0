package mchorse.bbs_mod.forms.renderers.constraint;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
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

        String bone = path.isEmpty() ? member : member.substring(path.length() + 1);
        ModelInstance model = form instanceof ModelForm && FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer ? renderer.getModel() : null;
        RigBone rig = model == null || model.model == null ? null : model.model.getBone(bone);

        /* The bones of a mob are measured from the ones they hang from */
        return rig == null ? new ConstraintReading(new Quaternionf(), measure(entry.origin(), entry.matrix())) : BoneConstraintApplier.read(model.model, rig, entry);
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
