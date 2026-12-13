package mchorse.bbs_mod.ui.film.replays.overlays;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayList;
import mchorse.bbs_mod.ui.forms.UINestedEdit;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

public class UIReplaysOverlayPanel extends UIOverlayPanel
{
    public UIReplayList replays;

    public UIElement properties;
    public UINestedEdit pickEdit;
    public UIToggle enabled;
    public UITextbox label;
    public UITextbox nameTag;
    public UIToggle shadow;
    public UITrackpad shadowSize;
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
    public UIToggle vanillaMobPlayback;

    private Consumer<Replay> callback;

    public UIReplaysOverlayPanel(UIFilmPanel filmPanel, Consumer<Replay> callback)
    {
        super(UIKeys.FILM_REPLAY_TITLE);

        this.resizable(420, 240);

        this.callback = callback;
        this.replays = new UIReplayList((l) -> this.callback.accept(l.isEmpty() ? null : l.get(0)), null, filmPanel);

        this.keys().register(Keys.DELETE, () -> this.replays.removeReplay())
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_REMOVE)
            .active(() -> this.replays.hasReplaySelection());
        this.keys().register(Keys.COPY, this.replays::copyReplay)
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_COPY)
            .active(() -> this.replays.hasReplaySelection());
        this.keys().register(Keys.CUT, this.replays::cutReplay)
            .active(() -> this.replays.hasReplaySelection());
        this.keys().register(Keys.PASTE, () ->
        {
            MapType data = Window.getClipboardMap("_CopyReplay");
            if (data != null) this.replays.pasteReplay(data);
        }).label(UIKeys.SCENE_REPLAYS_CONTEXT_PASTE).active(() -> Window.getClipboardMap("_CopyReplay") != null);
        this.keys().register(Keys.REPLAYS_DUPE, () -> this.replays.dupeReplay())
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_DUPE)
            .active(() -> this.replays.hasReplaySelection());

        this.pickEdit = new UINestedEdit((editing) ->
        {
            Replay r = this.replays.getSelectedReplayFirst();

            if (r != null)
            {
                this.replays.openFormEditor(r.form, editing, this.pickEdit::setForm);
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
        this.shadowSize.tooltip(UIKeys.FILM_REPLAY_SHADOW_SIZE);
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

            Replay first = this.replays.getSelectedReplayFirst();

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
        this.axesPreview = new UIToggle(UIKeys.FILM_REPLAY_AXES_PREVIEW, (b) ->
        {
            this.edit((replay) -> replay.axesPreview.set(b.getValue()));
        });
        this.pickAxesPreviewBone = new UIButton(UIKeys.FILM_REPLAY_PICK_AXES_PREVIEW, (b) ->
        {
            Replay replay = filmPanel.replayEditor.getReplay();

            if (replay == null || filmPanel.getData() == null)
            {
                return;
            }

            UIAnchorKeyframeFactory.displayAttachments(filmPanel, filmPanel.getData().replays.getList().indexOf(replay), replay.axesPreviewBone.get(), (s) -> this.edit((r) -> r.axesPreviewBone.set(s)));
        });

        this.vanillaMobPlayback = new UIToggle(UIKeys.FILM_REPLAY_VANILLA_MOB_PLAYBACK, (b) -> this.edit((replay) -> replay.vanillaMobPlayback.set(b.getValue())));
        this.vanillaMobPlayback.tooltip(UIKeys.FILM_REPLAY_VANILLA_MOB_PLAYBACK_TOOLTIP);

        this.properties = UI.scrollView(5, 6,
            UI.label(UIKeys.FILM_REPLAY_REPLAY),
            this.pickEdit, this.enabled,
            this.label, this.nameTag,
            this.shadow, this.shadowSize,
            UI.label(UIKeys.FILM_REPLAY_LOOPING),
            this.looping, this.actor, this.fp, this.faithfulInventory, this.faithfulItems,
            this.relative, UI.row(this.relativeOffsetX, this.relativeOffsetY, this.relativeOffsetZ),
            this.axesPreview, this.pickAxesPreviewBone
        );
        this.properties.relative(this.replays).x(1F).wTo(this.icons.area).h(1F);
        this.replays.relative(this.content).w(0.5F).h(1F);

        this.content.add(this.replays, this.properties);
    }

    @Override
    public void resize()
    {
        super.resize();
    }

    private void edit(Consumer<Replay> consumer)
    {
        if (consumer != null)
        {
            for (Replay replay : this.replays.getSelectedReplays())
            {
                consumer.accept(replay);
            }
        }
    }

    public void setReplay(Replay replay)
    {
        this.properties.setVisible(replay != null);

        if (replay != null)
        {
            this.pickEdit.setForm(replay.form.get());
            this.enabled.setValue(replay.enabled.get());
            this.label.setText(replay.label.get());
            this.nameTag.setText(replay.nameTag.get());
            this.shadow.setValue(replay.shadow.get());
            this.shadowSize.setValue(replay.shadowSize.get());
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
            this.vanillaMobPlayback.setValue(replay.vanillaMobPlayback.get());
            this.showVanillaMobPlayback(replay.form.get() instanceof MobForm);
        }
    }

    /** The toggle only makes sense for a replay that shows a mob. */
    private void showVanillaMobPlayback(boolean visible)
    {
        boolean present = this.properties.getChildren().contains(this.vanillaMobPlayback);

        if (visible && !present)
        {
            this.properties.add(this.vanillaMobPlayback);
            this.properties.resize();
        }
        else if (!visible && present)
        {
            this.properties.remove(this.vanillaMobPlayback);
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
        super.render(context);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

        this.content.area.render(context.batcher, Colors.A100);

        if (this.replays.getList().size() < 3)
        {
            UIDataUtils.renderRightClickHere(context, this.replays.area);
        }
    }
}
