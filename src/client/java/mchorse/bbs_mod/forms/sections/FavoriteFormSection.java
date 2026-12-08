package mchorse.bbs_mod.forms.sections;

import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.FavoriteFormCategory;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.Collections;
import java.util.List;

public class FavoriteFormSection extends FormSection
{
    private FavoriteFormCategory favorites;

    public FavoriteFormSection(FormCategories parent)
    {
        super(parent);
    }

    @Override
    public IKey getTitle()
    {
        return UIKeys.FORMS_LIST_TAB_FAVORITES;
    }

    @Override
    public void initiate()
    {
        this.favorites = new FavoriteFormCategory(this.parent, this.parent.visibility.get("favorites"));
    }

    @Override
    public List<FormCategory> getCategories()
    {
        return Collections.singletonList(this.favorites);
    }
}
