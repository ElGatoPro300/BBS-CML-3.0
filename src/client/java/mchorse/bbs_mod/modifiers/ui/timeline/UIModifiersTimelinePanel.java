package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.adapter.FormCapabilitiesBuilder;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.ModifierKeyframeUiCleanup;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.modifiers.ui.picker.UIModifierPickerMenu;
import mchorse.bbs_mod.modifiers.ui.stack.UIModifierList;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Film Modifiers timeline: mirrors the selected replay form's {@code modifiers}
 * stack, provides keyframe editing lanes for modifier parameters (phase 3f), and
 * context actions to add/reorder/remove modifiers.
 */
public class UIModifiersTimelinePanel extends UIElement
{
    private static final int VISIBLE_ROWS = 8;

    public final UILabel emptyHint;
    public final UIModifierList tracks;
    public final ModifierTrackListModel trackModel;
    public final UIKeyframeEditor keyframeEditor;

    private final UIFilmPanel film;

    private Replay lastReplay;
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

        this.keyframeEditor = new UIKeyframeEditor(
            consumer -> new UIFilmKeyframes(this.film.cameraEditor, consumer).absolute()
        )
            .target(this.film.editArea)
            .editPanelTopOffset(this.film::getEditPanelTopOffsetPx);
        this.keyframeEditor.setUndoId("modifiers_keyframe_editor");
        this.keyframeEditor.view.duration(() ->
        {
            Film currentFilm = this.film.getData();

            return currentFilm == null ? 0 : currentFilm.camera.calculateDuration();
        });
        this.keyframeEditor.view.backgroundRenderer(context ->
        {
            Film currentFilm = this.film.getData();

            if (currentFilm != null)
            {
                UIReplaysEditor.renderBackground(context, this.keyframeEditor.view, currentFilm.camera, 0);
            }
        });

        this.context(this::fillContextMenu);
        this.tracks.context(this::fillContextMenu);
        this.emptyHint.context(this::fillContextMenu);
        this.keyframeEditor.view.context(this::fillContextMenu);

        this.keyframeEditor.relative(this).x(0).y(0).w(1F).h(1F);
        this.emptyHint.relative(this).x(0).y(0).w(1F).h(1F);
        this.tracks.setVisible(false);

        this.add(this.keyframeEditor, this.emptyHint, this.tracks);
        this.updateEmptyHint();
    }

    public UIFilmPanel getFilm()
    {
        return this.film;
    }

    /**
     * Re-bind tracks from the current film replay form stack and modifier keyframe map.
     */
    public void syncFromFilm()
    {
        Replay replay = this.resolveReplay();
        Form form = replay == null ? null : replay.form.get();

        this.trackModel.bind(form == null ? null : form.modifiers);

        String fingerprint = this.trackModel.orderFingerprint();

        if (replay == this.lastReplay && fingerprint.equals(this.lastFingerprint))
        {
            return;
        }

        boolean resetView = this.lastReplay == null || this.lastFingerprint.isEmpty();

        this.lastReplay = replay;
        this.lastFingerprint = fingerprint;
        this.tracks.setStack(this.trackModel.getStack());
        this.updateEmptyHint();

        this.updateKeyframeSheets(replay, form);

        if (resetView && !this.trackModel.isEmpty())
        {
            this.keyframeEditor.view.resetView();
        }
    }

    @Override
    public void render(UIContext context)
    {
        this.syncFromFilm();
        super.render(context);
    }

    @SuppressWarnings("unchecked")
    private void updateKeyframeSheets(Replay replay, Form form)
    {
        this.keyframeEditor.view.removeAllSheets();

        if (replay == null || form == null || this.trackModel.isEmpty())
        {
            return;
        }

        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (modifier instanceof ShakeModifier shake)
            {
                String path = ModifierKeyframePaths.path(shake.instanceId.get(), "amount");
                KeyframeChannel<Float> channel = (KeyframeChannel<Float>) replay.modifierKeyframes.getOrCreate(path, KeyframeFactories.FLOAT);
                IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(shake.getType());

                IKey typeName = descriptor != null ? descriptor.getDisplayName() : IKey.constant(shake.getType().toString());
                IKey title = UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(typeName, UIKeys.FORMS_EDITORS_MODIFIERS_AMOUNT);
                int color = descriptor != null ? descriptor.getMenuAccentColor() : ShakeModifierClientDescriptor.MENU_COLOR;

                UIKeyframeSheet sheet = new UIKeyframeSheet(path, title, color, false, channel, shake.amount);

                if (descriptor != null && descriptor.getIcon() != null)
                {
                    sheet.icon(descriptor.getIcon());
                }

                this.keyframeEditor.view.addSheet(sheet);
            }
        }

        this.keyframeEditor.view.organizeTracks();
    }

    private void fillContextMenu(ContextMenuManager menu)
    {
        Form form = this.resolveForm();

        if (form == null)
        {
            return;
        }

        UIContext context = this.getContext();

        if (context != null && !this.trackModel.isEmpty())
        {
            UIKeyframeSheet sheet = this.keyframeEditor.view.getDopeSheet().getSheet(context.mouseY);

            if (sheet != null)
            {
                String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
                Modifier modifier = form.modifiers.findByInstanceId(instanceId);

                if (modifier != null)
                {
                    int index = form.modifiers.getAllTyped().indexOf(modifier);

                    if (index > 0)
                    {
                        menu.action(Icons.MOVE_UP, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP, () ->
                        {
                            form.modifiers.moveModifier(index, index - 1);
                            this.lastFingerprint = "";
                            this.syncFromFilm();
                        });
                    }

                    if (index < form.modifiers.size() - 1)
                    {
                        menu.action(Icons.MOVE_DOWN, UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN, () ->
                        {
                            form.modifiers.moveModifier(index, index + 1);
                            this.lastFingerprint = "";
                            this.syncFromFilm();
                        });
                    }

                    menu.action(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_REMOVE, Colors.RED, () ->
                    {
                        form.modifiers.removeModifier(modifier);
                        ModifierKeyframeUiCleanup.removeChannelsForModifier(this.getContext(), form, modifier);
                        this.lastFingerprint = "";
                        this.syncFromFilm();
                    });
                }
            }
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
    }

    private Replay resolveReplay()
    {
        return this.film.replayEditor.getReplay();
    }

    private Form resolveForm()
    {
        Replay replay = this.resolveReplay();

        return replay == null ? null : replay.form.get();
    }

    private void updateEmptyHint()
    {
        boolean empty = this.trackModel.isEmpty();

        this.emptyHint.setVisible(empty);
        this.keyframeEditor.setVisible(!empty);
        this.tracks.setVisible(false);
    }
}
