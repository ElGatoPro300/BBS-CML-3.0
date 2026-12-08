package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;

import net.minecraft.entity.Entity;

/** Where the game tells the capture that the player touched an entity. */
public final class MobCaptureHooks
{
    private MobCaptureHooks()
    {}

    /** Hitting or using an entity during a take adds it to the film. */
    public static void onEntityInteraction(Entity target)
    {
        if (!MobCaptureRecorder.isEnabled())
        {
            return;
        }

        Films films = BBSModClient.getFilms();
        Recorder recorder = films.getRecorder();

        if (recorder != null)
        {
            if (!recorder.hasNotStarted())
            {
                recorder.getMobCapture().tryCapture(recorder.film, recorder.getTick(), target);
            }

            return;
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (panel == null || panel.getData() == null)
        {
            return;
        }

        UIFilmController controller = panel.getController();

        if (controller.isRecording() && controller.getRecordingCountdown() <= 0)
        {
            films.getEditorMobCapture().tryCapture(panel.getData(), panel.getCursor(), target);
        }
    }
}
