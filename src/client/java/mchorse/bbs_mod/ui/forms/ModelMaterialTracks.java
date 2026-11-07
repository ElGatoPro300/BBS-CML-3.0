package mchorse.bbs_mod.ui.forms;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;

/** Discovers model descriptors before both replay and animation-state track construction. */
public final class ModelMaterialTracks
{
    public static void prepare(Form form)
    {
        if (form == null) return;
        if (form instanceof ModelForm modelForm)
        {
            ModelInstance model = ModelFormRenderer.getModel(modelForm);
            if (model != null)
            {
                for (String name : model.getMaterialNames()) modelForm.materials.ensure(name);
            }
        }
        for (BodyPart part : form.parts.getAllTyped()) prepare(part.getForm());
    }

    public static IKey title(BaseValueBasic<?> property)
    {
        if (property.getParent() instanceof FormMaterial material)
        {
            IKey channel = switch (property.getId())
            {
                case "texture" -> UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE;
                case "pbr_normal_intensity" -> UIKeys.MODEL_MATERIAL_NORMAL;
                default -> UIKeys.MODEL_MATERIAL_SPECULAR;
            };
            return UIKeys.MODEL_MATERIAL_TRACK.format(ValueMaterials.name(material.getId()), channel);
        }
        if (property.getId().equals("pbr_normal_intensity")) return UIKeys.MODEL_MATERIAL_NORMAL;
        if (property.getId().equals("pbr_specular_intensity")) return UIKeys.MODEL_MATERIAL_SPECULAR;
        return null;
    }

    private ModelMaterialTracks()
    {}
}
