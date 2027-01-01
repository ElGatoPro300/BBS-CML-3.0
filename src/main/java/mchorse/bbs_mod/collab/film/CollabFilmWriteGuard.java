package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;

import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiPredicate;

/**
 * Unified server-side write gate for every collaborative film mutation path (saves, deltas,
 * undo/redo, snapshots, recording baselines, and folder operations).
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabFilmWriteGuard
{
    private static volatile BiPredicate<String, String> extraLockPredicate;

    public static void setExtraLockPredicate(BiPredicate<String, String> predicate)
    {
        extraLockPredicate = predicate;
    }

    public static boolean isExtraLocked(String filmId, String branch)
    {
        BiPredicate<String, String> predicate = extraLockPredicate;

        return predicate != null && predicate.test(filmId, branch);
    }

    public static boolean canWrite(ServerPlayer player, String filmId)
    {
        return filmId != null && canWrite(player, filmId, CollabFilmBranchBridge.branchOf(filmId, player == null ? null : player.getUUID()), false);
    }

    public static boolean canWrite(ServerPlayer player, String filmId, String branch)
    {
        return canWrite(player, filmId, branch, false);
    }

    public static boolean canWriteBase(ServerPlayer player, String filmId, boolean recording)
    {
        if (player == null || filmId == null || filmId.isEmpty())
        {
            return false;
        }

        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return false;
        }

        if (recording && !BbsOpManager.canEdit(player, BbsOpDomain.RECORD))
        {
            return false;
        }

        if (CollabFilmServer.isFilmDeleted(filmId))
        {
            return false;
        }

        return AssetLockManager.canEdit(player, AssetLockType.FILM, filmId);
    }

    public static boolean canWrite(ServerPlayer player, String filmId, String branch, boolean recording)
    {
        return canWriteBase(player, filmId, recording) && !isExtraLocked(filmId, branch);
    }

    public static boolean canWriteFolder(ServerPlayer player, String folder)
    {
        if (player == null || folder == null || folder.isEmpty())
        {
            return false;
        }

        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return false;
        }

        String prefix = folder.endsWith("/") ? folder : folder + "/";

        for (String id : BBSMod.getFilms().getKeys())
        {
            if (!id.equals(folder) && !id.startsWith(prefix))
            {
                continue;
            }

            if (CollabFilmServer.isFilmDeleted(id)
                || !AssetLockManager.canEdit(player, AssetLockType.FILM, id)
                || isExtraLocked(id, CollabFilmBranchBridge.branchOf(id, player.getUUID())))
            {
                return false;
            }
        }

        return true;
    }

    private CollabFilmWriteGuard()
    {}
}
