package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

/** Material controls edit the form's Values; model defaults remain immutable. */
public final class UIModelMaterials extends UIElement
{
    public UIModelMaterials()
    {
        this.column(5).vertical().stretch().height(0);
    }

    public void setForm(ModelForm form, ModelInstance model)
    {
        this.removeAll();
        UITrackpad normal = new UITrackpad(value -> form.pbrNormalIntensity.set(value.floatValue()));
        UITrackpad specular = new UITrackpad(value -> form.pbrSpecularIntensity.set(value.floatValue()));
        normal.limit(0, 4).setValue(form.pbrNormalIntensity.get());
        specular.limit(0, 4).setValue(form.pbrSpecularIntensity.get());
        this.add(UI.label(UIKeys.MODEL_MATERIAL_NORMAL), normal, UI.label(UIKeys.MODEL_MATERIAL_SPECULAR), specular);

        if (model == null) return;

        for (String name : model.getMaterialNames())
        {
            FormMaterial material = form.materials.ensure(name);
            UIButton texture = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE, button ->
            {
                Link current = material.texture.get();
                UITexturePicker picker = UITexturePicker.open(this.getContext(), current == null ? model.getMaterialTexture(name) : current, material.texture::set);
                if (picker != null) picker.previewMaterial(form, name);
            });
            UITrackpad materialNormal = new UITrackpad(value -> BaseValue.edit(material, group ->
            {
                material.normal.setDirect(value.floatValue());
                material.inheritNormal.setDirect(false);
            }));
            UITrackpad materialSpecular = new UITrackpad(value -> BaseValue.edit(material, group ->
            {
                material.specular.setDirect(value.floatValue());
                material.inheritSpecular.setDirect(false);
            }));
            materialNormal.limit(0, 4).setValue(material.normal(form.pbrNormalIntensity.get()));
            materialSpecular.limit(0, 4).setValue(material.specular(form.pbrSpecularIntensity.get()));
            UIButton reset = new UIButton(UIKeys.VALUE_RESET, button ->
            {
                material.reset();
                materialNormal.setValue(material.normal(form.pbrNormalIntensity.get()));
                materialSpecular.setValue(material.specular(form.pbrSpecularIntensity.get()));
            });
            this.add(UI.label(IKey.constant(name)), texture, reset,
                UI.label(UIKeys.MODEL_MATERIAL_NORMAL), materialNormal, UI.label(UIKeys.MODEL_MATERIAL_SPECULAR), materialSpecular);
        }
    }
}
