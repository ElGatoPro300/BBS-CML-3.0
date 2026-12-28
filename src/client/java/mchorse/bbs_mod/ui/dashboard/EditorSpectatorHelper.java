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
    /** Whether the player was flying before the editor, as spectator leaves the flying flag on. */
    private static boolean savedFlying;

    private EditorSpectatorHelper()
    {}

    /**
     * Which flying state the field of view effect should read: while the editor holds the player
     * in spectator the flag is the editor's, so the one it will get back is used and nothing
     * changes when the editor closes
     */
    public static boolean flyingForFov(boolean flying)
    {
        return spectatorApplied && savedMode != GameMode.SPECTATOR ? savedFlying : flying;
    }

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

        /* Without the mod the server would still have the player in its own mode, and see the spectator as a cheat */
        if (!ClientNetwork.isIsBBSModOnServer())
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
            savedFlying = MinecraftClient.getInstance().player.getAbilities().flying;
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
        applyGameMode(restoreTo, savedFlying ? 1 : 0);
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
        applyGameMode(mode, -1);
    }

    /**
     * @param flying 1 or 0 sets the flying flag after the change, -1 leaves it as it is. Leaving
     *               spectator keeps the flag on, so the real state is given back explicitly.
     */
    private static void applyGameMode(GameMode mode, int flying)
    {
        if (!ClientNetwork.isIsBBSModOnServer())
        {
            return;
        }

        ClientPlayerInteractionManager interactions = MinecraftClient.getInstance().interactionManager;

        if (interactions != null && interactions.getCurrentGameMode() != mode)
        {
            interactions.setGameMode(mode);
        }

        if (flying >= 0 && MinecraftClient.getInstance().player != null)
        {
            MinecraftClient.getInstance().player.getAbilities().flying = flying == 1 && MinecraftClient.getInstance().player.getAbilities().allowFlying;
        }

        ClientNetwork.sendSetGameMode(mode, flying);
    }
}
