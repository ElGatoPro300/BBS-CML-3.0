package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.sections.FormSection;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Posted on the client before the form palette sections are built.
 */
public class RegisterFormSectionsEvent
{
    public void register(Function<FormCategories, FormSection> factory)
    {
        FormCategories.registerSection(factory);
    }

    /** Adds a form at the end of BBS's own "Extra" category. The factory runs each time the palette is built and must return a new form. */
    public void registerExtraForm(Supplier<Form> factory)
    {
        FormCategories.registerExtraForm(factory);
    }
}
