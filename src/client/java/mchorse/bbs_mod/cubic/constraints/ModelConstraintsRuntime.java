package mchorse.bbs_mod.cubic.constraints;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;

import org.joml.Matrix4f;

/** The last stage of a model's pose: what the constraints do to its bones, after FK, IK and physics have posed it. */
public final class ModelConstraintsRuntime
{
    private ModelConstraintsRuntime()
    {}

    /** @param placed where the form is, from what the root of its tree hangs from, or {@code null} when that is not known: only the limits act then */
    public static void apply(IModel model, ModelForm form, Matrix4f placed)
    {
        if (model != null && form != null && ModifiersFeatures.areConstraintsEnabled())
        {
            BoneConstraintApplier.apply(model, form, placed);
        }
    }
}
