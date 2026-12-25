package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.misc.PovCameraClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.modules.UILensModule;
import mchorse.bbs_mod.ui.film.clips.modules.UIPointModule;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;

/** Standard clip editor; camera references and edits use existing native contracts. */
public final class UIPovCameraClip extends UIClip<PovCameraClip>
{
    private UIToggle hands;
    private UIToggle hud;
    private UIToggle actions;
    private UIToggle crosshair;
    private UIToggle headLook;
    private UIToggle cameraShake;
    private UIToggle ropes;
    private UIToggle hardcoreLook;
    private UITrackpad fov;
    private UIButton perspective;
    private UIButton source;
    private UIButton record;
    private UIPointModule offset;

    public UIPovCameraClip(PovCameraClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        this.record = new UIButton(UIKeys.FILM_CONTROLLER_RECORD_TITLE, button ->
        {
            if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard
                && dashboard.getPanels().panel instanceof UIFilmPanel panel)
            {
                panel.getController().recordingSession.startPovClipTake(this.clip);
            }
        });
        this.source = new UIButton(UIKeys.CAMERA_PANELS_TARGET_TITLE, button ->
        {
            UIFilmPanel panel = this.getParent(UIFilmPanel.class);

            if (panel != null)
            {
                UIAnchorKeyframeFactory.displayActors(this.getContext(), panel.getController().getEntities(), this.clip.selector.get(),
                    index -> this.editor.editMultiple(this.clip.selector, index));
            }
        });
        this.hands = new UIToggle(UIKeys.POV_HANDS, button -> this.editor.editMultiple(this.clip.hands, value -> value.set(button.getValue())));
        this.ropes = new UIToggle(UIKeys.POV.get("ropes"), button -> this.editor.editMultiple(this.clip.ropes, value -> value.set(button.getValue())));
        this.ropes.tooltip(UIKeys.POV.get("ropes_tooltip"));
        this.hud = new UIToggle(UIKeys.HOTBAR.get("recorded_hud"), button -> this.editor.editMultiple(this.clip.hud, value -> value.set(button.getValue())));
        this.actions = new UIToggle(UIKeys.FORMS_EDITORS_ACTIONS_TITLE, button -> this.editor.editMultiple(this.clip.actions, value -> value.set(button.getValue())));
        this.crosshair = new UIToggle(UIKeys.POV_CROSSHAIR, button -> this.editor.editMultiple(this.clip.crosshair, value -> value.set(button.getValue())));
        this.headLook = new UIToggle(UIKeys.POV.get("head_look"), button -> this.editor.editMultiple(this.clip.headLook, value -> value.set(button.getValue())));
        this.cameraShake = new UIToggle(UIKeys.POV.get("camera_shake"), button -> this.editor.editMultiple(this.clip.cameraShake, value -> value.set(button.getValue())));
        this.hardcoreLook = new UIToggle(UIKeys.POV.get("head_bone"), button -> this.editor.editMultiple(this.clip.hardcoreLook, value -> value.set(button.getValue())));
        this.fov = new UITrackpad(value -> this.editor.editMultiple(this.clip.fov, target -> target.set(value.floatValue())));
        this.fov.limit(1D, 179D).tooltip(UIKeys.CAMERA_PANELS_FOV);
        this.perspective = new UIButton(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON, button ->
        {
            this.editor.editMultiple(this.clip.perspective, (this.clip.perspective.get() + 1) % 3);
            this.fillData();
        });
        this.offset = new UIPointModule(this.editor, UIKeys.CAMERA_PANELS_OFFSET).contextMenu();
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.POV.get("title"), this.source, this.record, this.perspective, this.headLook,
            this.hardcoreLook, this.cameraShake, this.hands, this.ropes, this.hud, this.actions, this.crosshair, this.fov,
            new UILensModule(() -> this.clip.fov.get(), (fov) ->
            {
                this.editor.editMultiple(this.clip.fov, target -> target.set(fov));
                this.fov.setValue(fov);
            })), this.offset);
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.hands.setValue(this.clip.hands.get());
        this.ropes.setValue(this.clip.ropes.get());
        this.hud.setValue(this.clip.hud.get());
        this.actions.setValue(this.clip.actions.get());
        this.crosshair.setValue(this.clip.crosshair.get());
        this.headLook.setValue(this.clip.headLook.get());
        this.cameraShake.setValue(this.clip.cameraShake.get());
        this.hardcoreLook.setValue(this.clip.hardcoreLook.get());
        this.hardcoreLook.setEnabled(this.clip.headLook.get());
        this.fov.setValue(this.clip.fov.get());
        this.offset.fill(this.clip.offset);
        this.perspective.label = switch (this.clip.perspective.get())
        {
            case 1 -> UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_BACK;
            case 2 -> UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_FRONT;
            default -> UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON;
        };
    }
}
