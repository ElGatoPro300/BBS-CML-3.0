package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.world.GameMode;

/**
 * Spectator mode for the Film panel, so the player's body does not collide with the replays
 * while editing. Leaving the film panel or BBS restores the previous game mode. Controlling an
 * actor needs a playable mode (attack, shield, damage), so the session can be suspended for
 * the duration of the control and resumed afterwards.
 */
public final class EditorSpectatorHelper
{
    private static GameMode savedMode;
    private static boolean spectatorApplied;
    private static boolean controlSuspended;

    private EditorSpectatorHelper()
    {}

    public static boolean isSpectatorEditorPanel(UIDashboardPanel panel)
    {
        return panel instanceof UIFilmPanel;
    }

    public static void syncForPanel(UIDashboardPanel panel)
    {
        if (BBSSettings.autoSpectatorInEditors == null || !BBSSettings.autoSpectatorInEditors.get())
        {
            restore();

            return;
        }

        if (isSpectatorEditorPanel(panel))
        {
            if (!controlSuspended)
            {
                enterSpectator();
            }
        }
        else
        {
            restore();
        }
    }

    public static void enterSpectator()
    {
        ClientPlayerInteractionManager interactions = MinecraftClient.getInstance().interactionManager;

        if (BBSSettings.autoSpectatorInEditors == null || !BBSSettings.autoSpectatorInEditors.get() || interactions == null || MinecraftClient.getInstance().player == null)
        {
            return;
        }

        GameMode current = interactions.getCurrentGameMode();

        if (current == GameMode.SPECTATOR)
        {
            if (!spectatorApplied)
            {
                /* Already spectator before opening the editor: keep that on restore */
                savedMode = GameMode.SPECTATOR;
                spectatorApplied = true;
            }

            return;
        }

        if (!spectatorApplied)
        {
            savedMode = current;
        }

        spectatorApplied = true;
        controlSuspended = false;
        applyGameMode(GameMode.SPECTATOR);
    }

    /**
     * Leave spectator while an actor is controlled, without forgetting the editor session
     */
    public static void suspendForControl()
    {
        if (!spectatorApplied || controlSuspended)
        {
            if (controlSuspended)
            {
                ensurePlayableForControl();
            }

            return;
        }

        controlSuspended = true;
        applyGameMode(playableMode());
    }

    /**
     * Keep a playable mode while controlling: a late server sync or a stray restore must not
     * leave the combat disabled
     */
    public static void ensurePlayableForControl()
    {
        ClientPlayerInteractionManager interactions = MinecraftClient.getInstance().interactionManager;

        if (controlSuspended && interactions != null && interactions.getCurrentGameMode() == GameMode.SPECTATOR)
        {
            applyGameMode(playableMode());
        }
    }

    /**
     * Back to spectator once the control ends
     */
    public static void resumeAfterControl()
    {
        if (!controlSuspended)
        {
            return;
        }

        controlSuspended = false;

        if (spectatorApplied)
        {
            applyGameMode(GameMode.SPECTATOR);
        }
    }

    public static void restore()
    {
        if (!spectatorApplied && !controlSuspended)
        {
            return;
        }

        GameMode restoreTo = savedMode == null ? GameMode.CREATIVE : savedMode;

        spectatorApplied = false;
        controlSuspended = false;
        savedMode = null;

        /* Always re-assert it on the client and on the server, as the local manager may
         * already match while the server (and the invisible flag) is still in spectator */
        applyGameMode(restoreTo);
    }

    private static GameMode playableMode()
    {
        return savedMode == null || savedMode == GameMode.SPECTATOR ? GameMode.CREATIVE : savedMode;
    }

    /**
     * Apply it locally first so the next click can attack immediately, then tell the server
     */
    private static void applyGameMode(GameMode mode)
    {
        ClientPlayerInteractionManager interactions = MinecraftClient.getInstance().interactionManager;

        if (interactions != null && interactions.getCurrentGameMode() != mode)
        {
            interactions.setGameMode(mode);
        }

        ClientNetwork.sendSetGameMode(mode);
    }
}
