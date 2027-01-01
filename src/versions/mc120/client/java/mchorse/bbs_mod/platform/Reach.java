package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** How far a player reaches. */
public final class Reach
{
    private Reach()
    {}

    public static double entities(Player player)
    {
        return Minecraft.getInstance().gameMode.hasFarPickRange() ? 6D : 3D;
    }

    public static double blocks(Player player)
    {
        return Minecraft.getInstance().gameMode.getPickRange();
    }
}
