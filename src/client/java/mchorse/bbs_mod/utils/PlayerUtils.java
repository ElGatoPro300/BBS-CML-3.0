package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.client.world.ServerCommandGuard;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.platform.ClientCalls;
import mchorse.bbs_mod.platform.Players;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class PlayerUtils
{
    /** @return false if the server has no BBS, where the player is never moved */
    public static boolean teleport(double x, double y, double z, float yaw, float pitch)
    {
        return teleport(x, y, z, yaw, yaw, pitch);
    }

    /** @return false if the server has no BBS, where the player is never moved */
    public static boolean teleport(double x, double y, double z, float yaw, float bodyYaw, float pitch)
    {
        if (!ServerCommandGuard.allow())
        {
            return false;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (!ClientNetwork.isIsBBSModOnServer())
        {
            String command = "tp " + Players.name(player.getGameProfile()) + " " + x + " " + y + " " + z + " " + yaw + " " + pitch;

            ClientCalls.command(player, command);
        }
        else
        {
            ClientNetwork.sendTeleport(x, y, z, yaw, bodyYaw, pitch);
            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.setYBodyRot(bodyYaw);
            player.setXRot(pitch);

            /* Seed the previous angles to the same pose so the procedural/limb lerp
             * does not snap from the pre-teleport look on the first look delta */
            player.yRotO = yaw;
            player.yHeadRotO = yaw;
            player.yBodyRotO = bodyYaw;
            player.xRotO = pitch;
        }

        return true;
    }

    public static void teleport(double x, double y, double z)
    {
        if (!ServerCommandGuard.allow())
        {
            return;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (!ClientNetwork.isIsBBSModOnServer())
        {
            ClientCalls.command(player, "tp " + Players.name(player.getGameProfile()) + " " + x + " " + y + " " + z);
        }
        else
        {
            ClientNetwork.sendTeleport(player, x, y, z);
        }
    }
}
