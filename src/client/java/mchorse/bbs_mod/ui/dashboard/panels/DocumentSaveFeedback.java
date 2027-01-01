package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.Notices;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * What the user is told about the save of a document. The confirmation is asked for before the save and taken by the
 * save that is started, which gives it once the document is written.
 */
final class DocumentSaveFeedback
{
    private boolean requested;

    /** Tells that a document was not written, also when the editor was closed meanwhile. */
    static void notifyFailed(String id)
    {
        IKey message = UIKeys.PANELS_SAVE_FAILED_NOTIFICATION.format(id);
        UIBaseMenu menu = UIScreen.getCurrentMenu();
        Minecraft client = Minecraft.getInstance();

        if (menu != null)
        {
            menu.context.notifyError(message);
        }
        else if (client.player != null)
        {
            Notices.chat(client.player, Component.literal(message.get()));
        }
    }

    void request()
    {
        this.requested = true;
    }

    /** @return whether a confirmation was asked for and nobody took it yet */
    boolean take()
    {
        boolean taken = this.requested;

        this.requested = false;

        return taken;
    }
}
