package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.ReadOnlyOverlay;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.pov.UIPovReplaySection;
import mchorse.bbs_mod.ui.forms.UINestedEdit;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

public class UIReplayPropertiesPanel extends UIElement
{
    private final UIFilmPanel filmPanel;

    public UIElement properties;
    public UINestedEdit pickEdit;
    public UIToggle enabled;
    public UITextbox label;
    public UITextbox nameTag;
    public UIToggle shadow;
    public UITrackpad shadowSize;
    public UITrackpad shadowSizeZ;
    public UITrackpad shadowOpacity;
    public UITrackpad shadowOffsetX;
    public UITrackpad shadowOffsetY;
    public UITrackpad shadowOffsetZ;
    public UITrackpad looping;
    public UIToggle actor;
    public UIToggle faithfulInventory;
    public UIToggle faithfulItems;
    public UIToggle fp;
    public UIToggle relative;
    public UITrackpad relativeOffsetX;
    public UITrackpad relativeOffsetY;
    public UITrackpad relativeOffsetZ;
    public UIToggle axesPreview;
    public UIButton pickAxesPreviewBone;
    public UIColor groupColor;

    private UIElement groupColorRow;
    private UIElement groupColorLabel;
    private UISection shadowSection;
    private UISection actorSection;
    private UISection relativeSection;
    private UISection axesPreviewSection;
    private UIReplayList list;
    private Replay currentReplay;
    private final UIPovReplaySection pov;

    public UIReplayPropertiesPanel(UIFilmPanel filmPanel)
    {
        this.filmPanel = filmPanel;

        this.pickEdit = new UINestedEdit((editing) ->
        {
            if (this.list == null)
            {
                return;
            }

            Replay r = this.list.getSelectedReplayFirst();

            if (r != null)
            {
                this.list.openFormEditor(r.form, editing, this.pickEdit::setForm);
            }
        });
        this.pickEdit.pick.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PICK_FORM);
        this.pickEdit.edit.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_EDIT_FORM);
        this.enabled = new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, (b) ->
        {
            this.edit((replay) -> replay.enabled.set(b.getValue()));
            filmPanel.getController().createEntities();
        });
        this.label = new UITextbox(1000, (s) -> this.edit((replay) -> replay.label.set(s)));
        this.label.textbox.setPlaceholder(UIKeys.FILM_REPLAY_LABEL);
        this.nameTag = new UITextbox(1000, (s) -> this.edit((replay) -> replay.nameTag.set(s)));
        this.nameTag.textbox.setPlaceholder(UIKeys.FILM_REPLAY_NAME_TAG);
        this.shadow = new UIToggle(UIKeys.FILM_REPLAY_SHADOW, (b) -> this.edit((replay) -> replay.shadow.set(b.getValue())));
        this.shadowSize = new UITrackpad((v) -> this.edit((replay) -> replay.shadowSize.set(v.floatValue())));
        this.shadowSize.limit(0D).tooltip(UIKeys.FILM_REPLAY_SHADOW_SIZE);
        this.shadowSizeZ = new UITrackpad((v) -> this.edit((replay) -> replay.shadowSizeZ.set(v.floatValue())));
        this.shadowSizeZ.limit(0D).tooltip(UIKeys.FILM_REPLAY_SHADOW_SIZE_Z);
        this.shadowOpacity = new UITrackpad((v) -> this.edit((replay) -> replay.shadowOpacity.set(v.floatValue())));
        this.shadowOpacity.limit(0D, 1D).tooltip(UIKeys.FILM_REPLAY_SHADOW_OPACITY);
        this.shadowOffsetX = new UITrackpad((v) -> this.edit((replay) -> replay.shadowOffsetX.set(v.floatValue())));
        this.shadowOffsetX.tooltip(UIKeys.FILM_REPLAY_SHADOW_OFFSET_X);
        this.shadowOffsetY = new UITrackpad((v) -> this.edit((replay) -> replay.shadowOffsetY.set(v.floatValue())));
        this.shadowOffsetY.tooltip(UIKeys.FILM_REPLAY_SHADOW_OFFSET_Y);
        this.shadowOffsetZ = new UITrackpad((v) -> this.edit((replay) -> replay.shadowOffsetZ.set(v.floatValue())));
        this.shadowOffsetZ.tooltip(UIKeys.FILM_REPLAY_SHADOW_OFFSET_Z);
        this.looping = new UITrackpad((v) -> this.edit((replay) -> replay.looping.set(v.intValue())));
        this.looping.limit(0).integer().tooltip(UIKeys.FILM_REPLAY_LOOPING_TOOLTIP);
        this.actor = new UIToggle(UIKeys.FILM_REPLAY_ACTOR, (b) ->
        {
            this.edit((replay) ->
            {
                replay.actor.set(b.getValue());

                /* Relative is camera-render only, so it is cleared with actor mode */
                if (b.getValue() && replay.relative.get())
                {
                    replay.relative.set(false);
                }
            });
            this.updateRelativeAvailability(b.getValue());
        });
        this.actor.tooltip(UIKeys.FILM_REPLAY_ACTOR_TOOLTIP);
        this.faithfulInventory = new UIToggle(UIKeys.ACTIONS_FAITHFUL_INVENTORY, toggle -> this.edit(replay -> replay.faithfulInventory.set(toggle.getValue())));
        this.faithfulItems = new UIToggle(UIKeys.ACTIONS_FAITHFUL_ITEMS, toggle -> this.edit(replay -> replay.faithfulItems.set(toggle.getValue())));
        this.fp = new UIToggle(UIKeys.FILM_REPLAY_FP, (b) ->
        {
            if (filmPanel.getData() != null)
            {
                for (Replay replay : filmPanel.getData().replays.getList())
                {
                    if (replay.fp.get())
                    {
                        replay.fp.set(false);
                    }
                }
            }

            Replay first = this.list == null ? null : this.list.getSelectedReplayFirst();

            if (first != null)
            {
                first.fp.set(b.getValue());
            }
        });
        this.relative = new UIToggle(UIKeys.CAMERA_PANELS_RELATIVE, (b) -> this.edit((replay) -> replay.relative.set(b.getValue())));
        this.relative.tooltip(UIKeys.FILM_REPLAY_RELATIVE_TOOLTIP);
        this.relativeOffsetX = new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.relativeOffset, (value) -> value.get().x = v)));
        this.relativeOffsetY = new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.relativeOffset, (value) -> value.get().y = v)));
        this.relativeOffsetZ = new UITrackpad((v) -> this.edit((replay) -> BaseValue.edit(replay.relativeOffset, (value) -> value.get().z = v)));
        this.axesPreview = new UIToggle(UIKeys.FILM_REPLAY_AXES_PREVIEW, (b) -> this.edit((replay) -> replay.axesPreview.set(b.getValue())));
        this.pickAxesPreviewBone = new UIButton(UIKeys.FILM_REPLAY_PICK_AXES_PREVIEW, (b) ->
        {
            Replay replay = filmPanel.replayEditor.getReplay();

            if (replay != null && filmPanel.getData() != null)
            {
                UIAnchorKeyframeFactory.displayAttachments(filmPanel, filmPanel.getData().replays.getList().indexOf(replay), replay.axesPreviewBone.get(), (s) ->
                {
                    this.edit((r) -> r.axesPreviewBone.set(s));
                });
            }
        });

        this.groupColor = new UIColor((c) -> this.edit((replay) ->
        {
            if (replay.isGroup.get())
            {
                replay.groupColor.set((c & 0x00FFFFFF) | Colors.A100);
            }
        }));
        UIIcon resetGroupColor = new UIIcon(Icons.REFRESH, (b) ->
        {
            this.edit((replay) ->
            {
                if (replay.isGroup.get())
                {
                    replay.groupColor.set(0);
                    this.groupColor.setColor(ReplayGroupController.getColor(replay));
                }
            });
        });
        resetGroupColor.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_RESET_GROUP_COLOR);
        this.groupColorLabel = UI.label(UIKeys.SCENE_REPLAYS_CONTEXT_GROUP_COLOR);
        this.groupColorRow = UI.row(this.groupColor, resetGroupColor);

        this.pov = new UIPovReplaySection(
            () ->
            {
                filmPanel.povEditor.setCategory(UIReplaysEditor.ReplayCategory.POV_HAND);
                filmPanel.showPanel(filmPanel.povEditor);
                filmPanel.getController().setPov(UIFilmController.CAMERA_MODE_FIRST_PERSON);
            },
            this::edit, this::editPovHandForm);
        this.shadowSection = new UISection(UIKeys.FILM_REPLAY_SHADOW, this.shadow, UI.row(this.shadowSize, this.shadowSizeZ), this.shadowOpacity, UI.row(this.shadowOffsetX, this.shadowOffsetY, this.shadowOffsetZ)).stateId("shadow");
        this.actorSection = new UISection(UIKeys.FILM_REPLAY_ACTOR, this.actor, this.fp, this.faithfulInventory, this.faithfulItems).stateId("actor");
        this.relativeSection = new UISection(UIKeys.CAMERA_PANELS_RELATIVE, this.relative,
            UI.row(this.relativeOffsetX, this.relativeOffsetY, this.relativeOffsetZ)).stateId("relative");
        this.axesPreviewSection = new UISection(UIKeys.FILM_REPLAY_AXES_PREVIEW, this.axesPreview, this.pickAxesPreviewBone).stateId("axes_preview");

        this.properties = UI.scrollView(5, 6,
            new UISection(UIKeys.FILM_REPLAY_REPLAY, this.pickEdit, this.enabled, this.label, this.nameTag,
                this.groupColorLabel, this.groupColorRow, UI.label(UIKeys.FILM_REPLAY_LOOPING), this.looping).stateId("replay"),
            this.shadowSection,
            this.actorSection,
            this.pov,
            this.relativeSection,
            this.axesPreviewSection
        );
        this.refreshEditPanelOffset();

        this.add(this.properties);
        this.setReplay(null);
    }

    public void refreshEditPanelOffset()
    {
        int top = this.filmPanel.getEditPanelTopOffsetPx();
        this.properties.relative(this).x(0).y(0, top).w(1F).h(1F, -top);
        this.resize();
    }

    public void attachReplayList(UIReplayList list)
    {
        this.list = list;
    }

    private void editPovHandForm(boolean editing)
    {
        Replay replay = this.list == null ? null : this.list.getSelectedReplayFirst();

        if (replay != null)
        {
            this.list.openPovHandEditor(replay, editing, this.pov.handForm::setForm);
        }
    }

    public Consumer<Form> getFormConsumer()
    {
        return this.pickEdit::setForm;
    }

    private void edit(Consumer<Replay> consumer)
    {
        if (consumer == null)
        {
            return;
        }

        if (this.currentReplay != null && this.currentReplay.isGroup.get())
        {
            consumer.accept(this.currentReplay);

            if (this.list != null)
            {
                this.list.refreshReplayList();
            }

            return;
        }

        if (this.list != null)
        {
            for (Replay replay : this.list.getSelectedReplays())
            {
                consumer.accept(replay);
            }
        }
    }

    public void setReplay(Replay replay)
    {
        this.currentReplay = replay;
        this.pov.fill(replay);
        this.properties.setVisible(replay != null);

        if (replay != null)
        {
            boolean isGroup = replay.isGroup.get();

            this.pickEdit.setVisible(!isGroup);
            this.nameTag.setVisible(!isGroup);
            this.groupColorLabel.setVisible(isGroup);
            this.groupColorRow.setVisible(isGroup);
            this.shadowSection.setVisible(!isGroup);
            this.actorSection.setVisible(!isGroup);
            this.pov.setVisible(!isGroup);
            this.relativeSection.setVisible(!isGroup);
            this.axesPreviewSection.setVisible(!isGroup);

            if (isGroup)
            {
                this.groupColor.setColor(ReplayGroupController.getColor(replay));
            }

            this.pickEdit.setForm(replay.form.get());
            this.enabled.setValue(replay.enabled.get());
            this.label.setText(replay.label.get());
            this.nameTag.setText(replay.nameTag.get());
            this.shadow.setValue(replay.shadow.get());
            this.shadowSize.setValue(replay.shadowSize.get());
            this.shadowSizeZ.setValue(replay.shadowSizeZ.get());
            this.shadowOpacity.setValue(replay.shadowOpacity.get());
            this.shadowOffsetX.setValue(replay.shadowOffsetX.get());
            this.shadowOffsetY.setValue(replay.shadowOffsetY.get());
            this.shadowOffsetZ.setValue(replay.shadowOffsetZ.get());
            this.looping.setValue(replay.looping.get());
            this.actor.setValue(replay.actor.get());
            this.faithfulInventory.setValue(replay.faithfulInventory.get());
            this.faithfulItems.setValue(replay.faithfulItems.get());
            this.fp.setValue(replay.fp.get());
            this.relative.setValue(replay.relative.get());
            this.relativeOffsetX.setValue(replay.relativeOffset.get().x);
            this.relativeOffsetY.setValue(replay.relativeOffset.get().y);
            this.relativeOffsetZ.setValue(replay.relativeOffset.get().z);
            this.updateRelativeAvailability(replay.actor.get());
            this.axesPreview.setValue(replay.axesPreview.get());
            this.properties.resize();
        }
    }

    private void updateRelativeAvailability(boolean actorMode)
    {
        boolean relativeAllowed = !actorMode;

        this.relative.setEnabled(relativeAllowed);
        this.relativeOffsetX.setEnabled(relativeAllowed);
        this.relativeOffsetY.setEnabled(relativeAllowed);
        this.relativeOffsetZ.setEnabled(relativeAllowed);
        this.relative.tooltip(relativeAllowed
            ? UIKeys.FILM_REPLAY_RELATIVE_TOOLTIP
            : UIKeys.FILM_REPLAY_RELATIVE_ACTOR_DISABLED_TOOLTIP);

        if (actorMode)
        {
            this.relative.setValue(false);
        }
    }

    @Override
    public void render(UIContext context)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceLight());
        }

        super.render(context);

        ReadOnlyOverlay.ensureAttached(this, !BbsOpClientState.canEdit(BbsOpDomain.FILM));
    }
}
