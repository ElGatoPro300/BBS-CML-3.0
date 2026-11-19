package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.Films;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;

/** On-demand world-playback policy; an editor or recording take never inherits an input lock. */
public final class PovPlaybackInput
{
    public static boolean isLocked()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Films films = BBSModClient.getFilms();
        if (client.player == null || client.currentScreen != null || films == null || films.getRecorder() != null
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
            || MinecraftClient.getInstance().options.togglePerspectiveKey.matchesKey(new KeyInput(key, scancode, 0));
    }

    public static void clearLiveUse()
    {
        if (isLocked())
        {
            MinecraftClient client = MinecraftClient.getInstance();
            client.options.attackKey.setPressed(false);
            client.options.useKey.setPressed(false);
            PovItemUseScope.clearLiveUse(client.player);
        }
    }

    private PovPlaybackInput()
    {}
}
