package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.StringUtils;

/** Tells the models of an actor which of their bones is being edited, for what the editors draw over them. */
public final class EditedBones
{
    private EditedBones()
    {}

    /** @param path the bone after the path of its form, or {@code null} for none */
    public static void set(Form root, String path)
    {
        if (root == null)
        {
            return;
        }

        clear(root);

        if (path != null && FormUtils.getForm(root, path) instanceof ModelForm form)
        {
            form.editedBone = StringUtils.fileName(path);
        }
    }

    private static void clear(Form form)
    {
        if (form instanceof ModelForm model)
        {
            model.editedBone = "";
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                clear(part.getForm());
            }
        }
    }
}
