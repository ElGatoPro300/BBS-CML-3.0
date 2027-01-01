package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/**
 * The form that is seen while one is edited.
 *
 * @param root   the whole form. The one of a replay has nothing of what its tracks say: the one of its actor does
 * @param entity who has it, or {@code null}
 * @param film   the panel of the film it is in, or {@code null}
 * @param index  the place of its replay in the film
 */
record SeenForm(Form root, IEntity entity, UIFilmPanel film, int index)
{
    /**
     * @param panel what edits the form
     * @param form  the form that is edited, or a body part of it
     * @return {@code null} when nothing is seen
     */
    static SeenForm find(UIElement panel, Form form)
    {
        UIFormEditor editor = panel.getParent(UIFormEditor.class);
        UIFilmPanel film = editor == null ? ReplayChoice.panelOf(panel.getContext()) : null;
        Replay replay = film == null ? null : film.replayEditor.getReplay();

        if (replay == null)
        {
            return new SeenForm(ConstraintMember.getRoot(form), editor == null ? null : editor.renderer.getTargetEntity(), null, -1);
        }

        int index = film.getData().replays.getList().indexOf(replay);
        IEntity entity = film.getController().getEntities().get(index);

        return entity == null || entity.getForm() == null ? null : new SeenForm(entity.getForm(), entity, film, index);
    }
}
