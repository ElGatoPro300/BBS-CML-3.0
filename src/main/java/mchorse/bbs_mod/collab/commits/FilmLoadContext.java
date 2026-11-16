package mchorse.bbs_mod.collab.commits;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * ThreadLocal bridge carrying the requesting player through {@link mchorse.bbs_mod.film.FilmManager}
 * load and save calls during server manager-data handling.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmLoadContext
{
    private static final ThreadLocal<ServerPlayerEntity> PLAYER = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> RESOLVING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> SAVING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static void set(ServerPlayerEntity player)
    {
        PLAYER.set(player);
    }

    public static void clear()
    {
        PLAYER.remove();
    }

    public static ServerPlayerEntity get()
    {
        return PLAYER.get();
    }

    public static boolean beginBranchLoad()
    {
        if (Boolean.TRUE.equals(RESOLVING.get()))
        {
            return false;
        }

        RESOLVING.set(Boolean.TRUE);

        return true;
    }

    public static void endBranchLoad()
    {
        RESOLVING.remove();
    }

    public static boolean beginBranchSave()
    {
        if (Boolean.TRUE.equals(SAVING.get()))
        {
            return false;
        }

        SAVING.set(Boolean.TRUE);

        return true;
    }

    public static void endBranchSave()
    {
        SAVING.remove();
    }

    private FilmLoadContext()
    {}
}
