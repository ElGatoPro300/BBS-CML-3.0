package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;

/** What keeps the items the hands of the player show in first person. */
public final class GameHands
{
    private GameHands()
    {}

    public static Object of(Minecraft client)
    {
        return client.player.firstPersonHandsAndItems();
    }
}
