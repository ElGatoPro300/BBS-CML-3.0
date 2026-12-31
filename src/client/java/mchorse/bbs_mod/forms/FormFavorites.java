package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;

import java.util.HashSet;
import java.util.Set;

/**
 * The model forms the user starred, kept in {@link BBSSettings#favoriteModelForms} by the
 * lower-case id of their model (the key 2.2 used too, so its favorites carry over).
 */
public final class FormFavorites
{
    private FormFavorites()
    {}

    /** The key of a form that can be a favorite, or null for the ones that cannot. */
    public static String keyOf(Form form)
    {
        if (!(form instanceof ModelForm model) || !model.hasModelFiles())
        {
            return null;
        }

        String id = model.model.get();

        return id == null || id.isBlank() ? null : id.toLowerCase();
    }

    public static Set<String> get()
    {
        Set<String> keys = BBSSettings.favoriteModelForms == null ? null : BBSSettings.favoriteModelForms.get();

        return keys == null ? Set.of() : keys;
    }

    public static boolean isFavorite(Form form)
    {
        String key = keyOf(form);

        return key != null && get().contains(key);
    }

    /** @return whether the form is a favorite now */
    public static boolean toggle(Form form)
    {
        String key = keyOf(form);

        if (key == null || BBSSettings.favoriteModelForms == null)
        {
            return false;
        }

        Set<String> updated = new HashSet<>(get());
        boolean added = updated.add(key);

        if (!added)
        {
            updated.remove(key);
        }

        BBSSettings.favoriteModelForms.set(updated);

        /* The picker rebuilds its cards from the categories when they are marked dirty */
        BBSModClient.getFormCategories().markDirty();

        return added;
    }
}
