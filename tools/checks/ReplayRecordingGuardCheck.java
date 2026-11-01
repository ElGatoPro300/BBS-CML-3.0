import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.ReplayRecordingGuard;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.notifications.UINotifications;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Run via check_java_fixture.run_fixture with client=True. Uses no user world or film. */
public final class ReplayRecordingGuardCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    private static void check(GuiGraphicsExtractor draw) throws Exception
    {
        require(BBSModClient.getDashboardIfCreated() == null, "Fixture must start without a dashboard");
        Method key = BBSModClient.class.getDeclaredMethod("keyRecordReplay");
        key.setAccessible(true);
        BBSModClient client = new BBSModClient();
        for (int i = 0; i < 20; i++) key.invoke(client);
        require(BBSModClient.getDashboardIfCreated() == null, "Recording hotkey constructed the dashboard");
        require(BBSModClient.getFilms().getRecorder() == null, "Invalid hotkey created a recorder");

        ReplayRecordingGuard guard = new ReplayRecordingGuard();
        Field field = ReplayRecordingGuard.class.getDeclaredField("notifications");
        field.setAccessible(true);
        UINotifications notifications = (UINotifications) field.get(guard);
        for (int i = 0; i < 20; i++) require(!guard.canRecord(null, null), "Missing film accepted");
        require(notifications.notifications.size() == 1, "Repeated hotkeys flooded notifications");
        Film film = new Film();
        require(!guard.canRecord(film, null), "Missing replay accepted");
        require(notifications.notifications.size() == 2, "Missing replay warning absent");
        Replay replay = film.replays.addReplay();
        require(guard.canRecord(film, replay), "Valid recording rejected");
        require(!guard.canRecord(film, new Replay("foreign")), "Replay from another film accepted");
        for (int i = 0; i < 80; i++) guard.update();
        require(notifications.notifications.isEmpty(), "Warning never expired");
        require(!guard.canRecord(null, null) && notifications.notifications.size() == 1, "Warning cannot reappear");

        Films films = new Films();
        films.startRecording(null, 0, 0);
        films.startRecording(film, -1, 0);
        films.startRecording(film, 10, 0);
        require(films.getRecorder() == null, "Invalid direct request allocated recorder state");

        String original = BBSModClient.getLanguageKey();
        try
        {
            for (String locale : new String[] {"en_us", "es_es", "ar_ar", "az_az", "de_de", "fa_ir", "fr_fr",
                "he_il", "hu_hu", "id_id", "ko_kr", "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th",
                "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"})
            {
                BBSModClient.reloadLanguage(locale);
                require(!UIKeys.FILM_RECORDING_NO_FILM.get().equals("bbs.ui.film.recording_no_film"), "Unresolved film key");
                require(!UIKeys.FILM_RECORDING_NO_REPLAY.get().equals("bbs.ui.film.recording_no_replay"), "Unresolved replay key");
                guard.reset();
                guard.canRecord(null, null);
                guard.canRecord(film, null);
                for (int i = 0; i < 8; i++) guard.update();
                guard.render(new Batcher2D(draw), 400, 0F);
            }
        }
        finally
        {
            BBSModClient.reloadLanguage(original);
            BBSModClient.getFilms().reset();
        }
        System.out.println("PASS: hotkey avoids dashboard creation; recording guards, warning deduplication/expiry, valid selection and 22 locale renders");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.gui.overlay() != null) return;
                this.tested = true;
                try
                {
                    check(draw);
                    client.stop();
                }
                catch (Throwable error)
                {
                    error.printStackTrace();
                    System.exit(1);
                }
            }));
    }
}
