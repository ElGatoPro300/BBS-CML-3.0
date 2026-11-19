package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.GameRules;

public class PermissionUtils
{
    public static boolean arePanelsAllowed(MinecraftServer server, ServerPlayerEntity player)
    {
        if (BbsOpManager.isActive())
        {
            return BbsOpManager.isPanelAllowed(player);
        }

        GameRules.BooleanRule rule = server.getOverworld().getGameRules().get(BBSMod.BBS_EDITING_RULE);
        boolean allowed = rule.get() || server.getPlayerManager().isOperator(player.getGameProfile());

        return allowed;
    }
}
