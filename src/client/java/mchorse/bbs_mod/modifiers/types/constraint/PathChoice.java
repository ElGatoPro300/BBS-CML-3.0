package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;
import java.util.function.Consumer;

/** The paths there are in the form of a replay: itself or some of its body parts. Nothing else can be chosen as a path. */
public final class PathChoice
{
    private PathChoice()
    {}

    /** Whether a form has some path among its body parts, which others of its parts and its bones can follow. */
    public static boolean hasOwnPath(Form root)
    {
        return PathForm.findAll(root).stream().anyMatch((path) -> !path.isEmpty());
    }

    public static boolean hasPath(Replay replay)
    {
        return !PathForm.findAll(replay.form.get()).isEmpty();
    }

    /** The path that is chosen with a form: the only one it has, or the first one. */
    public static String getFirst(Form root)
    {
        List<String> paths = PathForm.findAll(root);

        return paths.isEmpty() ? "" : paths.get(0);
    }

    public static IKey getLabel(Form root, String path)
    {
        PathForm form = PathForm.find(root, path);

        return form == null ? ConstraintLabels.common("problem.path") : IKey.constant(getName(form));
    }

    private static String getName(Form form)
    {
        String path = FormUtils.getPath(form);

        return path.isEmpty() ? form.getDisplayName() : form.getDisplayName() + " (" + path + ")";
    }

    /** @param none adds the choice of no path */
    public static void open(UIContext context, Form root, String chosen, boolean none, Consumer<String> callback)
    {
        if (context == null)
        {
            return;
        }

        context.replaceContextMenu((menu) ->
        {
            if (none)
            {
                menu.action(chosen.isEmpty() ? Icons.CHECKMARK : Icons.NONE, UIKeys.GENERAL_NONE, () -> callback.accept(""));
            }

            for (String path : PathForm.findAll(root))
            {
                menu.action(path.equals(chosen) ? Icons.CHECKMARK : Icons.CURVES, getLabel(root, path), () -> callback.accept(path));
            }

            if (!none && PathForm.findAll(root).isEmpty())
            {
                menu.action(Icons.NONE, UIKeys.GENERAL_NONE, () -> {});
            }
        });
    }
}
