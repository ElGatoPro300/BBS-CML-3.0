package mchorse.bbs_mod.ui.forms.categories;

import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.ui.forms.UIFormList;

public class UIFavoriteFormCategory extends UIFormCategory
{
    public UIFavoriteFormCategory(FormCategory category, UIFormList list)
    {
        super(category, list);
    }

    @Override
    public boolean hidesWhenEmpty()
    {
        return true;
    }
}
