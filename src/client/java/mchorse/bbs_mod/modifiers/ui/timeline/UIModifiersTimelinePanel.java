package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierList;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * Film Modifiers timeline: mirrors the selected replay form's {@code modifiers}
 * stack; right-click Add modifier mutates the form stack (phase 3e). Keyframe
 * lanes land in later slices.
 */
public class UIModifiersTimelinePanel extends UIElement
{
    private static final int VISIBLE_ROWS = 8;

    public final UILabel emptyHint;
    public final UIModifierList tracks;
    public final ModifierTrackListModel trackModel;

    private final UIFilmPanel film;

    private String lastFingerprint = "";

    public UIModifiersTimelinePanel(UIFilmPanel film)
    {
        this.film = film;
        this.trackModel = new ModifierTrackListModel();

        this.emptyHint = UI.label(UIKeys.FILM_WORKSPACE_MODIFIERS_EMPTY).background();

        this.tracks = new UIModifierList((selected) ->
        {
        });
        this.tracks.h(UIStringList.DEFAULT_HEIGHT * VISIBLE_ROWS);
        this.tracks.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, Direction.LEFT);

        this.context(this::fillContextMenu);
        this.tracks.context(this::fillContextMenu);
        this.emptyHint.context(this::fillContextMenu);

        this.column(4).vertical().stretch();
        this.add(this.tracks, this.emptyHint);
        this.updateEmptyHint();
    }

    public UIFilmPanel getFilm()
    {
        return this.film;
    }

    /**
     * Re-bind tracks from the current film replay form stack when order/ids change.
     */
    public void syncFromFilm()
    {
        Form form = this.resolveForm();

        this.trackModel.bind(form == null ? null : form.modifiers);

        String fingerprint = this.trackModel.orderFingerprint();

        if (fingerprint.equals(this.lastFingerprint))
        {
            return;
        }

        this.lastFingerprint = fingerprint;
        this.tracks.setStack(this.trackModel.getStack());
        this.updateEmptyHint();
    }

    @Override
    public void render(UIContext context)
    {
        this.syncFromFilm();
        super.render(context);
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        Form form = this.resolveForm();

        if (form == null)
        {
            return;
        }

        menu.action(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_ADD, () -> this.openPicker(form));
    }

    private void openPicker(Form form)
    {
        UIContext context = this.getContext();

        if (context == null || form == null)
        {
            return;
        }

        context.replaceContextMenu(new UIModifierPickerMenu(
            FormCapabilitiesBuilder.from(form),
            this::addModifierType,
            null
        ));
    }

    private void addModifierType(Link type)
    {
        Form form = this.resolveForm();

        if (form == null || type == null)
        {
            return;
        }

        form.modifiers.addModifier(ModifierRegistry.INSTANCE.create(type));
        this.lastFingerprint = "";
        this.syncFromFilm();

        int index = form.modifiers.size() - 1;

        if (index >= 0)
        {
            this.tracks.pick(index);
        }
    }

    private Form resolveForm()
    {
        Replay replay = this.film.replayEditor.getReplay();

        return replay == null ? null : replay.form.get();
    }

    private void updateEmptyHint()
    {
        boolean empty = this.trackModel.isEmpty();

        this.emptyHint.setVisible(empty);
        this.tracks.setVisible(!empty);
    }
}
