package mchorse.bbs_mod.modifiers.adapter;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.ShapeForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.shape.ShapeKind;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;

import java.util.Collections;

/**
 * Client adapter: builds a domain {@link FormCapabilities} snapshot from a form.
 * Limb geometry filling is deferred; v1 sets form type, bone-rig flag, whether the form has body parts and whether it has a texture.
 */
public final class FormCapabilitiesBuilder
{
    private FormCapabilitiesBuilder()
    {
    }

    public static FormCapabilities from(Form form)
    {
        if (form == null)
        {
            return FormCapabilities.EMPTY;
        }

        boolean hasBoneRig = form instanceof ModelForm || form instanceof MobForm;

        boolean hasTexture = OverlayTextureTracks.textureOf(form) != null;

        return new FormCapabilities(form.getFormId(), hasBoneRig, !form.parts.getAllTyped().isEmpty(), Collections.emptySet(), hasTexture, form instanceof PathForm path && !path.hasShape(), hasBoxes(form));
    }

    private static boolean hasBoxes(Form form)
    {
        if (form instanceof ShapeForm shape)
        {
            return shape.getKind() == ShapeKind.CUBE;
        }

        if (form instanceof ModelForm modelForm)
        {
            ModelInstance model = ModelFormRenderer.getModel(modelForm);

            /* One that is still being read is taken for the usual */
            return model == null || model.model instanceof Model;
        }

        return form instanceof MobForm || form instanceof BlockForm || form instanceof ItemForm || form instanceof StructureForm;
    }
}
