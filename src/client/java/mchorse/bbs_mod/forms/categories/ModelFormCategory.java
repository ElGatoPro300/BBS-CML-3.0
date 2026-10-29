package mchorse.bbs_mod.forms.categories;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.forms.categories.UIModelFormCategory;

public class ModelFormCategory extends FormCategory
{
    private final String parentId;

    public ModelFormCategory(IKey title, ValueBoolean visibility)
    {
        this(title, visibility, "");
    }

    public ModelFormCategory(IKey title, ValueBoolean visibility, String parentId)
    {
        super(title, visibility);

        this.parentId = parentId;
    }

    @Override
    public String getParentId()
    {
        return this.parentId;
    }

    @Override
    public UIFormCategory createUI(UIFormList list)
    {
        return new UIModelFormCategory(this, list);
    }
}
