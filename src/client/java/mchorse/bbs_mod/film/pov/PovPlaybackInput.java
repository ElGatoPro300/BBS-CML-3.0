package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Films;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/** On-demand world-playback policy; an editor or recording take never inherits an input lock. */
public final class PovPlaybackInput
{
    public static boolean isLocked()
    {
        Minecraft client = Minecraft.getInstance();
        Films films = BBSModClient.getFilms();
        if (client.player == null || client.gui.screen() != null || films == null || films.getRecorder() != null
            || Films.getActiveEditor() != null)
        {
            return false;
        }
        PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
        return frame != null && films.getControllers().stream().anyMatch(controller -> controller.film == frame.film() && !controller.hasFinished());
    }

    public static boolean allowsKey(int key, int scancode)
    {
        return BBSModClient.matchesPlaybackControlKey(key, scancode)
            || Minecraft.getInstance().options.keyTogglePerspective.matches(new KeyEvent(key, scancode, 0, false));
    }

    public static void clearLiveUse()
    {
        if (isLocked())
        {
            Minecraft client = Minecraft.getInstance();
            client.options.keyAttack.setDown(false);
            client.options.keyUse.setDown(false);
            PovItemUseScope.clearLiveUse(client.player);
        }
    }

    private PovPlaybackInput()
    {}
}
