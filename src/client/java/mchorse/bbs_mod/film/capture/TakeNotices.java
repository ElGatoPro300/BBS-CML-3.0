package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.Notices;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** Tells the author what a take leaves out: once over the hotbar while it runs, and in the editor when it ends. */
final class TakeNotices
{
    private TakeNotices()
    {}

    static void duringTake(IKey message)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null)
        {
            Notices.overlay(player, Component.literal(message.get()));
        }
    }

    /** The editor is back on the screen in the next turn of the game. */
    static void afterTake(IKey message)
    {
        Minecraft.getInstance().execute(() ->
        {
            UIBaseMenu menu = UIScreen.getCurrentMenu();

            if (menu != null)
            {
                menu.context.notifyError(message);
            }
        });
    }
}
