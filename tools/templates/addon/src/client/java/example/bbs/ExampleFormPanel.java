package example.bbs;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.forms.editors.forms.UIModelForm;
import mchorse.bbs_mod.ui.forms.editors.panels.UIFormPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

public class ExampleFormPanel extends UIFormPanel<ModelForm>
{
    private final UITrackpad strength;

    public ExampleFormPanel(UIModelForm editor)
    {
        super(editor);
        this.strength = new UITrackpad(value ->
        {
            if (this.form instanceof ExampleForm example)
            {
                BaseValue.edit(example.strength, property -> property.set(value.floatValue()));
            }
        });
        this.options.add(UI.label(L10n.lang("bbs_example.strength")), this.strength);
    }

    @Override
    public void startEdit(ModelForm form)
    {
        super.startEdit(form);
        this.strength.setEnabled(form instanceof ExampleForm);
        this.strength.setValue(form instanceof ExampleForm example ? example.strength.get() : 0F);
    }
}
