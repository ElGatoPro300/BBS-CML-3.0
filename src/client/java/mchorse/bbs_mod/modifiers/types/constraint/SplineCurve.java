package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.cubic.ik.SplineCurveMaker;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.function.Consumer;

/** Adds to a model the path that one of its chains is over already, from the form editor or from a film. */
final class SplineCurve
{
    private SplineCurve()
    {}

    /**
     * @param panel  where it is asked for, which tells the editor
     * @param form   the one with the chain, as it is edited
     * @param bone   the last bone of the chain
     * @param linked gets where the new path is, from the root of the form
     * @return whether it was made
     */
    static boolean create(UIElement panel, Form form, String bone, int length, Consumer<String> linked)
    {
        UIContext context = panel.getContext();
        UIFormEditor editor = panel.getParent(UIFormEditor.class);
        UIFilmPanel film = editor == null ? ReplayChoice.panelOf(context) : null;
        Replay replay = film == null ? null : film.replayEditor.getReplay();
        Form root = ConstraintMember.getRoot(form);
        Form seen = root;
        IEntity entity = null;

        if (editor != null)
        {
            entity = editor.renderer.getTargetEntity();
        }
        else if (replay != null)
        {
            /* The form of a replay has nothing of what its tracks say: the one of its actor does */
            entity = film.getController().getEntities().get(film.getData().replays.getList().indexOf(replay));
            seen = entity == null ? null : entity.getForm();
        }

        PathForm path = new PathForm();
        SplineCurveMaker.Curve curve = seen == null ? null : measure(seen, FormUtils.getPath(form), entity, bone, length, path.detail.get());

        if (curve == null)
        {
            return false;
        }

        BodyPart part = new BodyPart("");

        path.points.set(curve.points());
        part.setForm(path);
        part.bone.set(curve.bone());

        if (replay != null)
        {
            /* The values inside of the form of a replay tell nobody: the one that has the form does */
            BaseValue.edit(replay.form, IValueListener.FLAG_UNMERGEABLE, (value) -> form.parts.addBodyPart(part));
        }
        else
        {
            form.parts.addBodyPart(part);
        }

        linked.accept(FormUtils.getPath(path));

        if (film != null)
        {
            film.getController().createEntities();
            film.replayEditor.updateChannelsList();
        }
        else if (editor != null)
        {
            editor.refreshFormList();
        }

        return true;
    }

    private static SplineCurveMaker.Curve measure(Form root, String path, IEntity entity, String bone, int length, int detail)
    {
        Form form = path.isEmpty() ? root : FormUtils.getForm(root, path);
        IEntity wearer = entity;

        for (Form at = form; at.getParent() instanceof BodyPart part && part.getManager() != null; at = part.getManager().getOwner())
        {
            /* The first one, from the form up, that does not go by the entity of the actor has its own */
            if (!part.useTarget.get())
            {
                wearer = part.getEntity();

                break;
            }
        }

        return FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer ? SplineCurveMaker.create(renderer, wearer, 0F, bone, length, detail) : null;
    }
}
