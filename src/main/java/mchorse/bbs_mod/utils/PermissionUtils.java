package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRules;

public class PermissionUtils
{
    public static boolean arePanelsAllowed(MinecraftServer server, ServerPlayer player)
    {
        if (BbsOpManager.isActive())
        {
            return BbsOpManager.isPanelAllowed(player);
        }

        GameRules.BooleanValue rule = server.overworld().getGameRules().getRule(BBSMod.BBS_EDITING_RULE);
        boolean allowed = rule.get() || server.getPlayerList().isOp(player.getGameProfile());

        return allowed;
    }
}
