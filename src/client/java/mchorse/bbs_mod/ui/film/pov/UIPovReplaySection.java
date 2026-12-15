package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.UINestedEdit;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;

/** Replay properties remain an orchestrator; POV controls use the same dock and undo system. */
public final class UIPovReplaySection extends UISection
{
    private final UIToggle recording;
    private final UIToggle recordAll;
    private final UIToggle recordCameraShake;
    private final UIToggle cameraShake;
    private final UIToggle hardcoreLook;
    private final UIToggle ropes;
    private final UIToggle recordEffects;
    private final UIToggle recordBosses;
    private final UIToggle recordChat;
    private final UIToggle recordToasts;
    private final UIToggle recordMenus;
    private final UIToggle recordGuis;
    private final UIToggle recordScreenEffects;
    private final UIToggle recordParticles;
    public final UINestedEdit handForm;

    public UIPovReplaySection(Runnable previewAction, Consumer<Consumer<Replay>> edit, Consumer<Boolean> editForm)
    {
        super(UIKeys.POV.get("title"));

        this.recording = new UIToggle(UIKeys.POV.get("record"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.enabled.set(button.getValue()))));
        this.recordAll = new UIToggle(UIKeys.POV.get("record_all"), button -> edit.accept(replay ->
        {
            BaseValue.edit(replay.pov, value -> replay.pov.setAllCapture(button.getValue()));
            this.fill(replay);
        }));
        this.recordCameraShake = new UIToggle(UIKeys.POV.get("record_camera_shake"), button ->
            this.editCapture(edit, replay -> replay.pov.recordCameraShake.set(button.getValue())));
        this.cameraShake = new UIToggle(UIKeys.POV.get("camera_shake"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.cameraShake.set(button.getValue()))));
        this.hardcoreLook = new UIToggle(UIKeys.POV.get("head_bone"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.hardcoreLook.set(button.getValue()))));
        this.ropes = new UIToggle(UIKeys.POV.get("ropes"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.ropes.set(button.getValue()))));
        this.ropes.tooltip(UIKeys.POV.get("ropes_tooltip"));
        this.recordEffects = new UIToggle(UIKeys.POV.get("record_effects"), button ->
            this.editCapture(edit, replay -> replay.pov.overlays.recordEffects.set(button.getValue())));
        this.recordBosses = new UIToggle(UIKeys.POV.get("record_bosses"), button ->
            this.editCapture(edit, replay -> replay.pov.overlays.recordBosses.set(button.getValue())));
        this.recordChat = new UIToggle(UIKeys.POV.get("record_chat"), button ->
            this.editCapture(edit, replay -> replay.pov.recordChat.set(button.getValue())));
        this.recordToasts = new UIToggle(UIKeys.POV.get("record_toasts"), button ->
            this.editCapture(edit, replay -> replay.pov.recordToasts.set(button.getValue())));
        this.recordMenus = new UIToggle(UIKeys.POV.get("record_menus"), button ->
            this.editCapture(edit, replay -> replay.pov.recordMenus.set(button.getValue())));
        this.recordGuis = new UIToggle(UIKeys.POV.get("record_guis"), button ->
            this.editCapture(edit, replay -> replay.pov.recordGuis.set(button.getValue())));
        this.recordScreenEffects = new UIToggle(UIKeys.POV.get("record_screen_effects"), button ->
            this.editCapture(edit, replay -> replay.pov.recordScreenEffects.set(button.getValue())));
        this.recordParticles = new UIToggle(UIKeys.POV.get("record_particles"), button ->
            this.editCapture(edit, replay -> replay.pov.recordParticles.set(button.getValue())));
        UIButton preview = new UIButton(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON, button ->
            previewAction.run());
        this.handForm = new UINestedEdit(editForm);
        this.handForm.pick.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PICK_FORM);
        this.handForm.edit.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_EDIT_FORM);

        this.addFields(this.recording, this.recordAll, this.recordCameraShake, this.recordEffects, this.recordBosses, this.recordChat, this.recordToasts, this.recordMenus, this.recordGuis, this.recordScreenEffects, this.recordParticles, this.cameraShake, this.hardcoreLook, this.ropes, preview,
            UI.label(UIKeys.POV_HANDS), this.handForm);
        this.stateId("pov");
    }

    private void editCapture(Consumer<Consumer<Replay>> edit, Consumer<Replay> change)
    {
        edit.accept(replay ->
        {
            BaseValue.edit(replay.pov, value -> change.accept(replay));
            this.recordAll.setValue(replay.pov.allCaptureEnabled());
        });
    }

    public void fill(Replay replay)
    {
        this.recording.setValue(replay != null && replay.pov.enabled.get());
        this.recordAll.setValue(replay != null && replay.pov.allCaptureEnabled());
        this.recordCameraShake.setValue(replay != null && replay.pov.recordCameraShake.get());
        this.cameraShake.setValue(replay != null && replay.pov.cameraShake.get());
        this.hardcoreLook.setValue(replay != null && replay.pov.hardcoreLook.get());
        this.ropes.setValue(replay != null && replay.pov.ropes.get());
        this.recordEffects.setValue(replay != null && replay.pov.overlays.recordEffects.get());
        this.recordBosses.setValue(replay != null && replay.pov.overlays.recordBosses.get());
        this.recordChat.setValue(replay != null && replay.pov.recordChat.get());
        this.recordToasts.setValue(replay != null && replay.pov.recordToasts.get());
        this.recordMenus.setValue(replay != null && replay.pov.recordMenus.get());
        this.recordGuis.setValue(replay != null && replay.pov.recordGuis.get());
        this.recordScreenEffects.setValue(replay != null && replay.pov.recordScreenEffects.get());
        this.recordParticles.setValue(replay != null && replay.pov.recordParticles.get());
        this.handForm.setForm(replay == null ? null : replay.pov.hand.baseForm.get());
    }
}
