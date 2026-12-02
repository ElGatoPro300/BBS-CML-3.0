package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueLink;

/**
 * Takes away the images laid over the textures of a tree of forms. A pass of the modifiers starts from nothing, so a layer that
 * stops acting (disabled, removed, before its first key) leaves what was below.
 */
public final class OverlayTextureLayers
{
    private OverlayTextureLayers()
    {
    }

    /** Clears one layer of the textures of the form and of every body part below it. */
    public static void clear(Form form, ValueLink.Layer layer)
    {
        if (form == null)
        {
            return;
        }

        clearOwn(form, layer);

        for (BodyPart part : form.parts.getAllTyped())
        {
            clear(part.getForm(), layer);
        }
    }

    /** Clears one layer of the textures of the form alone. */
    public static void clearOwn(Form form, ValueLink.Layer layer)
    {
        ValueLink texture = OverlayTextureTracks.textureOf(form);

        if (texture != null)
        {
            texture.setLayer(layer, null);
        }

        if (form instanceof ModelForm model)
        {
            for (BaseValue value : model.materials.getAll())
            {
                if (value instanceof FormMaterial material)
                {
                    material.texture.setLayer(layer, null);
                }
            }
        }
    }
}
