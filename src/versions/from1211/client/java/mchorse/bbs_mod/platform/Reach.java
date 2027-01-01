package mchorse.bbs_mod.platform;

import net.minecraft.world.entity.player.Player;

/** How far a player reaches. */
public final class Reach
{
    private Reach()
    {}

    public static double entities(Player player)
    {
        return player.entityInteractionRange();
    }

    public static double blocks(Player player)
    {
        return player.blockInteractionRange();
    }
}
