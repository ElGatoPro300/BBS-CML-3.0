package example.bbs;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;

import java.util.List;

public class ExampleSection extends FormSection
{
    private List<FormCategory> categories = List.of();

    public ExampleSection(FormCategories parent)
    {
        super(parent);
    }

    @Override
    public IKey getTitle()
    {
        return L10n.lang("bbs_example.group");
    }

    @Override
    public void initiate()
    {
        FormCategory category = new FormCategory(this.getTitle(), new ValueBoolean("bbs_example", true));
        category.addForm(BBSMod.getForms().create(Link.create("bbs_example:model")));
        this.categories = List.of(category);
    }

    @Override
    public List<FormCategory> getCategories()
    {
        return this.categories;
    }
}
