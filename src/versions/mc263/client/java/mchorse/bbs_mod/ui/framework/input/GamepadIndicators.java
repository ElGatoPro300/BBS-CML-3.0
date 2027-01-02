package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * What the gamepad tells on its own: the light, red while recording, and that its battery is running out.
 */
final class GamepadIndicators
{
    private static final int LOW_BATTERY = 15;
    /** Charge from which running out is worth telling again. */
    private static final int FINE_BATTERY = 25;
    private static final long BATTERY_CHECK_MS = 15000L;

    private final GamepadDevice device;
    private long lastCheck;
    private boolean warned;

    private static boolean isRecording(UIBaseMenu menu)
    {
        Recorder recorder = BBSModClient.getFilms() == null ? null : BBSModClient.getFilms().getRecorder();

        if (recorder != null)
        {
            return !recorder.hasNotStarted();
        }

        UIFilmPanel film = GamepadContexts.getFilm(menu);

        return film != null && film.getController().isRecording();
    }

    GamepadIndicators(GamepadDevice device)
    {
        this.device = device;
    }

    /** Called every tick, as the light also has to tell about the recordings that are done out of the menus. */
    void update()
    {
        if (!BBSSettings.gamepadMode.get())
        {
            return;
        }

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (GamepadSettings.isUsingLight())
        {
            this.device.setLight(isRecording(menu) ? Colors.RED : BBSSettings.primaryColor(0));
        }

        if (menu != null && System.currentTimeMillis() - this.lastCheck > BATTERY_CHECK_MS)
        {
            this.lastCheck = System.currentTimeMillis();
            this.checkBattery(menu);
        }
    }

    private void checkBattery(UIBaseMenu menu)
    {
        int battery = this.device.getBattery();

        if (battery < 0 || battery >= FINE_BATTERY)
        {
            this.warned = false;
        }
        else if (battery <= LOW_BATTERY && !this.warned)
        {
            this.warned = true;
            menu.context.notifyError(UIKeys.GAMEPAD_BATTERY_LOW.format(battery));
        }
    }
}
