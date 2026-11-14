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
    private final UIToggle cameraShake;
    private final UIToggle hardcoreLook;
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
        this.cameraShake = new UIToggle(UIKeys.POV.get("camera_shake"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.cameraShake.set(button.getValue()))));
        this.hardcoreLook = new UIToggle(UIKeys.POV.get("head_bone"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.hardcoreLook.set(button.getValue()))));
        this.recordEffects = new UIToggle(UIKeys.POV.get("record_effects"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.overlays.recordEffects.set(button.getValue()))));
        this.recordBosses = new UIToggle(UIKeys.POV.get("record_bosses"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.overlays.recordBosses.set(button.getValue()))));
        this.recordChat = new UIToggle(UIKeys.POV.get("record_chat"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.recordChat.set(button.getValue()))));
        this.recordToasts = new UIToggle(UIKeys.POV.get("record_toasts"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.recordToasts.set(button.getValue()))));
        this.recordMenus = new UIToggle(UIKeys.POV.get("record_menus"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.recordMenus.set(button.getValue()))));
        this.recordGuis = new UIToggle(UIKeys.POV.get("record_guis"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.recordGuis.set(button.getValue()))));
        this.recordScreenEffects = new UIToggle(UIKeys.POV.get("record_screen_effects"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.recordScreenEffects.set(button.getValue()))));
        this.recordParticles = new UIToggle(UIKeys.POV.get("record_particles"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.recordParticles.set(button.getValue()))));
        UIButton preview = new UIButton(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON, button ->
            previewAction.run());
        this.handForm = new UINestedEdit(editForm);
        this.handForm.pick.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PICK_FORM);
        this.handForm.edit.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_EDIT_FORM);

        this.addFields(this.recording, this.recordEffects, this.recordBosses, this.recordChat, this.recordToasts, this.recordMenus, this.recordGuis, this.recordScreenEffects, this.recordParticles, this.cameraShake, this.hardcoreLook, preview,
            UI.label(UIKeys.POV_HANDS), this.handForm);
        this.stateId("pov");
    }

    public void fill(Replay replay)
    {
        this.recording.setValue(replay != null && replay.pov.enabled.get());
        this.cameraShake.setValue(replay != null && replay.pov.cameraShake.get());
        this.hardcoreLook.setValue(replay != null && replay.pov.hardcoreLook.get());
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
