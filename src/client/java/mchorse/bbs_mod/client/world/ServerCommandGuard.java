package mchorse.bbs_mod.client.world;

import mchorse.bbs_mod.storage.ClientServerFilmStorage;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;

/**
 * Every command the mod sends on its own goes through here: a server without BBS never gets one, as it could
 * punish the player for it.
 */
public final class ServerCommandGuard
{
    private ServerCommandGuard()
    {}

    /** Whether commands can be sent to this server. When they cannot, the open menu tells the user why. */
    public static boolean allow()
    {
        if (!ClientServerFilmStorage.isLocalServerMode())
        {
            return true;
        }

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu != null)
        {
            menu.context.notifyError(UIKeys.UTILITY_COMMANDS_BLOCKED);
        }

        return false;
    }
}
