package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.client.world.ServerCommandGuard;
import mchorse.bbs_mod.network.ClientNetwork;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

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

        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (!ClientNetwork.isIsBBSModOnServer())
        {
            String command = "tp " + player.getName().getString() + " " + x + " " + y + " " + z + " " + yaw + " " + pitch;

            player.networkHandler.sendChatCommand(command);
        }
        else
        {
            ClientNetwork.sendTeleport(x, y, z, yaw, bodyYaw, pitch);
            player.setYaw(yaw);
            player.setHeadYaw(yaw);
            player.setBodyYaw(bodyYaw);
            player.setPitch(pitch);

            /* Seed the previous angles to the same pose so the procedural/limb lerp
             * does not snap from the pre-teleport look on the first look delta */
            player.lastYaw = yaw;
            player.lastHeadYaw = yaw;
            player.lastBodyYaw = bodyYaw;
            player.lastPitch = pitch;
        }

        return true;
    }

    public static void teleport(double x, double y, double z)
    {
        if (!ServerCommandGuard.allow())
        {
            return;
        }

        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (!ClientNetwork.isIsBBSModOnServer())
        {
            player.networkHandler.sendChatCommand("tp " + player.getName().getString() + " " + x + " " + y + " " + z);
        }
        else
        {
            ClientNetwork.sendTeleport(player, x, y, z);
        }
    }
}
