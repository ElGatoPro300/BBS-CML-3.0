import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIRecordOverlayPanel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

/** Native replay-record button and group overlay through capture merge and whole-take undo/redo. */
public final class PovWorldClientCheckEditorRecording
{
    private Float countdown;
    private BaseType before;
    private int stage;

    public boolean step(UIFilmPanel panel)
    {
        Replay replay = panel.getData().replays.getList().getFirst();
        if (this.stage == 0)
        {
            this.countdown = BBSSettings.recordingCountdown.getRuntimeValue();
            BBSSettings.recordingCountdown.setRuntimeValue(0.1F);
            panel.setCursor(0);
            replay.pov.enabled.set(true);
            Pose pose = new Pose();
            PoseTransform main = new PoseTransform();
            main.translate.y = 0.25F;
            pose.transforms.put("main", main);
            replay.pov.hand.itemPose.insert(0F, pose);
            panel.getUndoHandler().submitUndo();
            panel.getUndoHandler().reset();
            this.before = replay.pov.toData();
            panel.preview.recordReplay.callback.accept(panel.preview.recordReplay);
            UIRecordOverlayPanel groups = panel.getRoot().getChildren(UIRecordOverlayPanel.class).getFirst();
            groups.all.callback.accept(groups.all);
            PovWorldClientCheck.require(panel.getController().isRecording(), "Normal replay-record button did not start an editor take");
            this.stage = 1;
        }
        else if (this.stage == 1 && panel.getController().getRecordingCountdown() == 0 && panel.getCursor() >= 6)
        {
            panel.preview.recordReplay.callback.accept(panel.preview.recordReplay);
            PovWorldClientCheck.require(!panel.getController().isRecording(), "Normal replay-record button did not stop its editor take");
            BaseType captured = replay.pov.toData();
            PovWorldClientCheck.require(!captured.equals(this.before) && !replay.pov.hand.mainItem.isEmpty()
                && replay.pov.hand.itemPose.interpolate(0F).transforms.get("main").translate.y == 0.25F,
                "Editor recording did not merge POV samples or overwrote its authored item pose");
            panel.getUndoHandler().submitUndo();
            panel.undo();
            PovWorldClientCheck.require(replay.pov.toData().equals(this.before), "Native film undo did not restore the complete earlier POV take");
            panel.redo();
            PovWorldClientCheck.require(replay.pov.toData().equals(captured), "Native film redo did not restore the complete captured POV take");
            this.restore();
            this.stage = 2;
            System.out.println("PASS: actual editor replay-record button/group overlay, countdown, POV capture merge, preserved authored item pose and complete take undo/redo");
        }
        return this.stage == 2;
    }

    public void restore()
    {
        if (this.stage != 0) BBSSettings.recordingCountdown.setRuntimeValue(this.countdown);
    }
}
