package mchorse.bbs_mod.platform;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** What a player reads. */
public final class Notices
{
    private Notices()
    {}

    public static void chat(Player player, Component text)
    {
        player.displayClientMessage(text, false);
    }

    /** Over the hotbar, and only for a moment. */
    public static void overlay(Player player, Component text)
    {
        player.displayClientMessage(text, true);
    }
}
