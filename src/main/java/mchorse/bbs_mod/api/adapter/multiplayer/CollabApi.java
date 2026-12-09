package mchorse.bbs_mod.api.adapter.multiplayer;

import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Public read-only server facade over BBS collaborative permissions ({@code /bbs collab op})
 * and asset locks so addons can honor server-configured access rules.
 */
public final class CollabApi
{
    public static boolean isPermissionsActive()
    {
        return BbsOpManager.isActive();
    }

    public static int getPermissionLevel(ServerPlayerEntity player)
    {
        return BbsOpManager.getLevel(player);
    }

    public static boolean canEdit(ServerPlayerEntity player, BbsOpDomain domain)
    {
        return BbsOpManager.canEdit(player, domain);
    }

    public static boolean canEditAsset(ServerPlayerEntity player, AssetLockType type, String assetId)
    {
        return AssetLockManager.canEdit(player, type, assetId);
    }

    public static boolean canWriteFilm(ServerPlayerEntity player, String filmId)
    {
        return AssetLockManager.canWriteFilm(player, filmId);
    }

    private CollabApi()
    {}
}
