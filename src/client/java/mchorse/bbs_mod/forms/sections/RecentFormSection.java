package mchorse.bbs_mod.forms.sections;

import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.categories.RecentFormCategory;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.Collections;
import java.util.List;

public class RecentFormSection extends FormSection
{
    private RecentFormCategory recent;

    public RecentFormSection(FormCategories parent)
    {
        super(parent);
    }

    @Override
    public IKey getTitle()
    {
        return UIKeys.FORMS_CATEGORIES_RECENT;
    }

    @Override
    public void initiate()
    {
        if (this.recent == null)
        {
            this.recent = new RecentFormCategory(this.parent.visibility.get("recent"));
        }
    }

    @Override
    public List<FormCategory> getCategories()
    {
        return Collections.singletonList(this.recent);
    }
}
