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
    public final UINestedEdit handForm;

    public UIPovReplaySection(Runnable previewAction, Consumer<Consumer<Replay>> edit, Consumer<Boolean> editForm)
    {
        super(UIKeys.POV.get("title"));

        this.recording = new UIToggle(UIKeys.POV.get("record"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.enabled.set(button.getValue()))));
        this.cameraShake = new UIToggle(UIKeys.POV.get("camera_shake"), button ->
            edit.accept(replay -> BaseValue.edit(replay.pov, value -> replay.pov.cameraShake.set(button.getValue()))));
        UIButton preview = new UIButton(UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON, button ->
            previewAction.run());
        this.handForm = new UINestedEdit(editForm);
        this.handForm.pick.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PICK_FORM);
        this.handForm.edit.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_EDIT_FORM);

        this.addFields(this.recording, this.cameraShake, preview,
            UI.label(UIKeys.POV_HANDS), this.handForm);
        this.stateId("pov");
    }

    public void fill(Replay replay)
    {
        this.recording.setValue(replay != null && replay.pov.enabled.get());
        this.cameraShake.setValue(replay != null && replay.pov.cameraShake.get());
        this.handForm.setForm(replay == null ? null : replay.pov.hand.baseForm.get());
    }
}
