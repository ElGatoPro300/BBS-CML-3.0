package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.platform.Operators;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public class PermissionUtils
{
    public static boolean arePanelsAllowed(MinecraftServer server, ServerPlayer player)
    {
        if (BbsOpManager.isActive())
        {
            return BbsOpManager.isPanelAllowed(player);
        }

        return BBSMod.BBS_EDITING_RULE.isOn(server) || Operators.has(server, player.getGameProfile());
    }
}
