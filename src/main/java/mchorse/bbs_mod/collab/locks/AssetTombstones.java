package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;

/**
 * Server adapter managing deleted-model tombstones in {@code <world>/bbs/asset_tombstones.json}.
 */
public final class AssetTombstones
{
    private static final AssetTombstoneStore STORE = new AssetTombstoneStore();

    private AssetTombstones()
    {}

    public static void onServerStarted(MinecraftServer server)
    {
        if (server == null)
        {
            STORE.clear();

            return;
        }

        File worldDir = server.getWorldPath(LevelResource.ROOT).toFile();
        File target = new File(new File(worldDir, BBSMod.MOD_ID), "asset_tombstones.json");

        STORE.load(target);
    }

    public static void onServerStopping()
    {
        STORE.save();
    }

    public static void onServerStopped()
    {
        STORE.clear();
    }

    public static void markDeleted(String modelId)
    {
        STORE.markDeleted(modelId, System.currentTimeMillis());
    }

    public static void unmark(String modelId)
    {
        STORE.unmark(modelId);
    }

    public static boolean isTombstoned(String modelId)
    {
        return STORE.isTombstoned(modelId, System.currentTimeMillis());
    }
}
