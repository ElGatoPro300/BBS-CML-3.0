import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.pov.UIPovReplaySection;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;

/** Native bulk/family capture controls retain playback state and participate in undo. */
public final class PovUiClientCheckCapture
{
    private static UIToggle toggle(UIPovReplaySection section, String key)
    {
        return section.getChildren(UIToggle.class).stream().filter(value -> value.label.get().equals(UIKeys.POV.get(key).get())).findFirst().orElseThrow();
    }

    private static void click(UIToggle toggle, boolean value)
    {
        toggle.setValue(value);
        toggle.callback.accept(toggle);
    }

    public static void verify(UIBaseMenu menu, UIPovReplaySection section, Replay replay)
    {
        boolean recording = replay.pov.enabled.get();
        boolean playback = replay.pov.cameraShake.get();
        UIFormUndoHandler undo = new UIFormUndoHandler(menu.main);
        replay.preCallback(undo::handlePreValues);
        UIToggle all = toggle(section, "record_all");
        click(all, false);
        if (replay.pov.allCaptureEnabled() || replay.pov.recordCameraShake.get() || replay.pov.recordGuis.get()
            || replay.pov.overlays.recordBosses.get() || replay.pov.overlays.recordEffects.get()
            || replay.pov.enabled.get() != recording || replay.pov.cameraShake.get() != playback)
        {
            throw new AssertionError("Bulk capture control missed a family or changed recording/playback opt-ins");
        }
        undo.submitUndo();
        undo.getUndoManager().undo(replay);
        section.fill(replay);
        if (!replay.pov.allCaptureEnabled() || !all.getValue()) throw new AssertionError("Bulk capture undo did not restore every family and control");
        undo.getUndoManager().redo(replay);
        section.fill(replay);
        if (replay.pov.allCaptureEnabled() || all.getValue()) throw new AssertionError("Bulk capture redo failed");
        click(toggle(section, "record_camera_shake"), true);
        if (!replay.pov.recordCameraShake.get() || all.getValue()) throw new AssertionError("Individual capture control changed unrelated families");
        click(all, true);
        click(toggle(section, "record_guis"), false);
        if (all.getValue() || !replay.pov.recordCameraShake.get()) throw new AssertionError("Aggregate capture control did not follow individual switches");
        replay.pov.recordCameraShake.set(false);
        Replay copy = new Replay("capture-options-copy");
        copy.fromData(replay.toData());
        if (copy.pov.recordCameraShake.get() || copy.pov.recordGuis.get() || !copy.pov.recordChat.get()) throw new AssertionError("Capture-family switches did not persist independently");
        replay.pov.setAllCapture(true);
        section.fill(replay);
        replay.resetCallbacks();
        System.out.println("PASS: native bulk and individual POV capture controls, aggregate state, undo/redo and persistence");
    }
}
