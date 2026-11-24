package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

/**
 * What a pose modifier may write to: the transform of a form, the transform
 * of a body part, or the pose of the bones of a model, whichever the caller is
 * evaluating (the others are {@code null}). The chain locates the host inside
 * the tree of the stack's owner.
 *
 * @param form          the host form
 * @param formTransform the form's transform delta, or {@code null}
 * @param pose          the bone pose of a model form, or {@code null}
 * @param partTransform the transform of a body part, or {@code null}
 * @param part          the body part, or {@code null}
 * @param prefix        body-part chain from the stack owner to the host ({@code ""} for the owner)
 * @param positionPath  stable property-path prefix from the owner to the host
 */
public record PoseTarget(
    Form form,
    Transform formTransform,
    Pose pose,
    Transform partTransform,
    BodyPart part,
    String prefix,
    String positionPath
)
{
    /** The fade of the animation state that armed the frame of the host (1 for anything else). */
    public float blend()
    {
        return this.form == null ? 1F : this.form.modifierPlayback.getBlend();
    }

    public boolean isForm()
    {
        return this.formTransform != null;
    }

    public boolean isPose()
    {
        return this.pose != null;
    }

    public boolean isBodyPart()
    {
        return this.partTransform != null && this.part != null;
    }
}
