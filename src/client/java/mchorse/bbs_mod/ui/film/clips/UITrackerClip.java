package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.modifiers.TrackerClip;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.film.clips.widgets.UIBitToggle;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.utils.clips.Clips;

public class UITrackerClip extends UIClip<TrackerClip>
{
    private static final String EMBED_ID = "tracker_keyframes";

    public UIButton selector;
    public UIButton group;

    public UIPointModule point;
    public UIPointModule angle;
    public UITrackpad fov;
    public UIToggle lookAt;
    public UIToggle relative;
    public UIBitToggle active;

    public UIToggle useKeyframes;
    public UIButton edit;
    public UIKeyframeEditor keyframes;

    public UISection targetSection;
    public UISection fovSection;
    public UISection keyframesSection;

    public UITrackerClip(TrackerClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    public void registerUI()
    {
        super.registerUI();

        this.selector = new UIButton(UIKeys.CAMERA_PANELS_TARGET_TITLE, (b) ->
        {
            UIFilmPanel panel = this.getParent(UIFilmPanel.class);

            if (panel != null)
            {
                UIAnchorKeyframeFactory.displayActors(this.getContext(), panel.getController().getEntities(), this.clip.selector.get(), (i) -> this.clip.selector.set(i));
            }
        });
        this.selector.tooltip(UIKeys.CAMERA_PANELS_TARGET_TOOLTIP);
        this.group = new UIButton(UIKeys.GENERIC_KEYFRAMES_ANCHOR_PICK_ATTACHMENT, (b) ->
        {
            UIAnchorKeyframeFactory.displayAttachments(this.getParent(UIFilmPanel.class), this.clip.selector.get(), this.clip.group.get(), (attachment) -> this.clip.group.set(attachment));
        });

        this.point = new UIPointModule(this.editor, UIKeys.CAMERA_PANELS_OFFSET).contextMenu();
        this.angle = new UIPointModule(this.editor, UIKeys.CAMERA_PANELS_ANGLE).contextMenu();
        this.fov = new UITrackpad((v) -> this.clip.fov.set(v.floatValue()));
        this.fov.tooltip(UIKeys.CAMERA_PANELS_FOV);
        this.lookAt = new UIToggle(UIKeys.CAMERA_PANELS_LOOK_AT, b -> this.clip.lookAt.set(b.getValue()));
        this.relative = new UIToggle(UIKeys.CAMERA_PANELS_RELATIVE, b -> this.clip.relative.set(b.getValue()));
        this.active = new UIBitToggle((value) -> this.clip.active.set(value)).all();

        this.keyframes = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.view.backgroundRenderer((context) ->
        {
            UIReplaysEditor.renderBackground(context, this.keyframes.view, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId(EMBED_ID);

        this.useKeyframes = new UIToggle(UIKeys.SCREEN_PANELS_USE_KEYFRAMES, (b) -> this.toggleKeyframes(b.getValue()));
        this.useKeyframes.tooltip(UIKeys.SCREEN_PANELS_USE_KEYFRAMES_TOOLTIP);

        this.edit = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
        {
            if (!this.clip.useKeyframes.get())
            {
                return;
            }

            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.targetSection = new UISection(UIKeys.CAMERA_PANELS_TARGET, this.selector, this.group, this.lookAt, this.relative, this.active);
        this.fovSection = new UISection(UIKeys.CAMERA_PANELS_FOV, this.fov);
        this.keyframesSection = new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.useKeyframes, this.edit);

        this.panels.add(this.targetSection, this.point, this.angle, this.fovSection, this.keyframesSection);
    }

    /**
     * Turning keyframe mode on seeds the empty channels from the static values, so playback starts
     * from what is on screen. Turning it off folds the values playing right now back into the
     * statics, so the camera does not snap.
     */
    private void toggleKeyframes(boolean enabled)
    {
        float tick = this.getClipTick();

        if (enabled)
        {
            this.clip.useKeyframes.set(true);
            this.clip.ensureChannelsSeeded();
            this.updateSheets();
        }
        else
        {
            this.clip.offset.set(this.clip.evaluateOffset(tick));
            this.clip.angle.set(this.clip.evaluateAngle(tick));
            this.clip.fov.set(this.clip.evaluateFov(tick));
            this.clip.selector.set(this.clip.evaluateTarget(tick));
            this.clip.group.set(this.clip.evaluateAttachment(tick));
            this.clip.useKeyframes.set(false);

            if (this.keyframes.hasParent())
            {
                this.editor.embedView(null);
            }
        }

        this.fillData();
    }

    /** The playhead as a tick local to this clip, the time the channels are sampled at. */
    private float getClipTick()
    {
        return Math.max(0, this.editor.getCursor() - this.clip.tick.get());
    }

    private void updateSheets()
    {
        this.keyframes.setChannels(this.clip.channels);

        for (UIKeyframeSheet sheet : this.keyframes.view.getGraph().getSheets())
        {
            if ("target".equals(sheet.id))
            {
                sheet.title = UIKeys.CAMERA_PANELS_TARGET;
            }
            else if ("attachment".equals(sheet.id))
            {
                sheet.title = IKey.constant("attachment");
            }
            else if ("kf_fov".equals(sheet.id))
            {
                sheet.title = IKey.constant("fov");
            }
        }
    }

    @Override
    public void fillData()
    {
        super.fillData();

        boolean keyframed = this.clip.useKeyframes.get();

        this.point.fill(this.clip.offset);
        this.angle.fill(this.clip.angle);
        this.fov.setValue(this.clip.fov.get());
        this.lookAt.setValue(this.clip.lookAt.get());
        this.relative.setValue(this.clip.relative.get());
        this.active.setValue(this.clip.active.get());

        this.useKeyframes.setValue(keyframed);
        this.edit.setEnabled(keyframed);

        /* Statics are ignored while keyframe mode drives the tracker */
        this.point.setEnabled(!keyframed);
        this.angle.setEnabled(!keyframed);
        this.fov.setEnabled(!keyframed);

        /* Rebuilding the sheets on every scrub or edit would clear the keyframe selection */
        if (this.keyframes.view.getGraph().getSheets().size() != this.clip.channels.length)
        {
            this.updateSheets();
        }
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.clip.useKeyframes.get() ? this.keyframes : null;
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (data.getString("embed").equals(EMBED_ID) && this.clip.useKeyframes.get())
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        if (this.keyframes.hasParent())
        {
            data.putString("embed", EMBED_ID);
        }
    }
}
