package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.utils.StringUtils;

/** Tells the models of an actor which of their bones is being edited, and its paths which of their points, for what the editors draw over them. */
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

        Form form = path == null ? null : FormUtils.getForm(root, path);

        if (form instanceof ModelForm model)
        {
            model.editedBone = StringUtils.fileName(path);
        }
        else if (form instanceof PathForm line)
        {
            String point = PathPointTracks.getAnyPoint(StringUtils.fileName(path));

            line.editedPoint = point == null ? "" : point;
        }
    }

    private static void clear(Form form)
    {
        if (form instanceof ModelForm model)
        {
            model.editedBone = "";
        }
        else if (form instanceof PathForm line)
        {
            line.editedPoint = "";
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
