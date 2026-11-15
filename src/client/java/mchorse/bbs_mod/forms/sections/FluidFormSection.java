package mchorse.bbs_mod.forms.sections;

import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.List;

public final class FluidFormSection extends FormSection
{
    private FormCategory fluids;

    public FluidFormSection(FormCategories parent)
    {
        super(parent);
    }

    @Override
    public IKey getTitle()
    {
        return UIKeys.FORMS_EDITORS_FLUID_TITLE;
    }

    @Override
    public void initiate()
    {
        this.fluids = new FormCategory(UIKeys.FORMS_EDITORS_FLUID_TITLE, this.parent.visibility.get("fluids"));
        IKey[] modeLabels = new IKey[] {
            UIKeys.FORMS_EDITORS_FLUID_MODE_OCEAN,
            UIKeys.FORMS_EDITORS_FLUID_MODE_PROCEDURAL,
            UIKeys.FORMS_EDITORS_FLUID_MODE_DROP
        };

        for (int mode = 0; mode < modeLabels.length; mode++)
        {
            FluidForm form = new FluidForm();
            form.mode.set(mode);
            form.name.set(modeLabels[mode].get());
            this.fluids.addForm(form);
        }
    }

    @Override
    public List<FormCategory> getCategories()
    {
        return List.of(this.fluids);
    }
}
