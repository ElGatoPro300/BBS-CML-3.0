package mchorse.bbs_mod.modifiers.adapter;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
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

        return new FormCapabilities(form.getFormId(), hasBoneRig, !form.parts.getAllTyped().isEmpty(), Collections.emptySet(), hasTexture, form instanceof PathForm path && !path.hasShape());
    }
}
