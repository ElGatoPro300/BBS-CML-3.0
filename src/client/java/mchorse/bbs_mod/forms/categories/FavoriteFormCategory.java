package mchorse.bbs_mod.forms.categories;

import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.FormFavorites;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.forms.sections.ModelFormSection;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.categories.UIFavoriteFormCategory;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** The starred model forms, found among the model categories each time they change; it has no forms of its own to save. */
public class FavoriteFormCategory extends FormCategory
{
    private final FormCategories categories;

    private final List<Form> cache = new ArrayList<>();
    private Set<String> cachedKeys;
    private long cachedUpdate = -1L;

    public FavoriteFormCategory(FormCategories categories, ValueBoolean visibility)
    {
        super(UIKeys.FORMS_LIST_TAB_FAVORITES, visibility);

        this.categories = categories;
    }

    @Override
    public List<Form> getForms()
    {
        return Collections.unmodifiableList(this.collect());
    }

    @Override
    public List<Form> getDirectForms()
    {
        return this.collect();
    }

    private List<Form> collect()
    {
        Set<String> keys = FormFavorites.get();
        long update = this.categories.getLastUpdate();

        if (keys == this.cachedKeys && update == this.cachedUpdate)
        {
            return this.cache;
        }

        this.cachedKeys = keys;
        this.cachedUpdate = update;
        this.cache.clear();

        for (FormSection section : this.categories.getSections())
        {
            if (!(section instanceof ModelFormSection))
            {
                continue;
            }

            for (FormCategory category : section.getCategories())
            {
                for (Form form : category.getDirectForms())
                {
                    if (FormFavorites.isFavorite(form))
                    {
                        this.cache.add(form);
                    }
                }
            }
        }

        this.cache.sort((a, b) -> a.getDisplayName().compareToIgnoreCase(b.getDisplayName()));

        return this.cache;
    }

    @Override
    public UIFormCategory createUI(UIFormList list)
    {
        return new UIFavoriteFormCategory(this, list);
    }
}
