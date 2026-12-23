package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/** Tells the author what a take leaves out: once over the hotbar while it runs, and in the editor when it ends. */
final class TakeNotices
{
    private TakeNotices()
    {}

    static void duringTake(IKey message)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (player != null)
        {
            player.sendMessage(Text.literal(message.get()), true);
        }
    }

    /** The editor is back on the screen in the next turn of the game. */
    static void afterTake(IKey message)
    {
        MinecraftClient.getInstance().execute(() ->
        {
            UIBaseMenu menu = UIScreen.getCurrentMenu();

            if (menu != null)
            {
                menu.context.notifyError(message);
            }
        });
    }
}
