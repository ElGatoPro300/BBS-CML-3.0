package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.utils.UIUtils;

/** Moves of the film cursor shared by the key bindings and the timeline toolbar. */
public final class FilmTransportActions
{
    private FilmTransportActions()
    {}

    public static void togglePlayback(UIFilmPanel panel)
    {
        panel.togglePlayback();
        UIUtils.playClick();
    }

    public static void step(UIFilmPanel panel, int ticks)
    {
        panel.setCursor(panel.getCursor() + ticks);
    }

    public static void jump(UIFilmPanel panel, int direction)
    {
        step(panel, direction * BBSSettings.editorJump.get());
    }

    public static void nextClip(UIFilmPanel panel)
    {
        panel.setCursor(panel.getData().camera.findNextTick(panel.getCursor()));
    }

    public static void previousClip(UIFilmPanel panel)
    {
        panel.setCursor(panel.getData().camera.findPreviousTick(panel.getCursor()));
    }
}
