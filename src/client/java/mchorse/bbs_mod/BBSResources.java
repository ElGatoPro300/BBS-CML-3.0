package mchorse.bbs_mod;

import mchorse.bbs_mod.utils.watchdog.WatchDog;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

import net.minecraft.client.Minecraft;

import java.io.File;

public class BBSResources
{
    private static WatchDog watchDog;

    public static void init()
    {
        setupWatchdog();

        /* Item components are bound during connection configuration in 26.1. */
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> BBSModClient.getFormCategories().setup());
    }

    public static void setupWatchdog()
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        watchDog = new WatchDog(assetsFolder, false, (runnable) -> Minecraft.getInstance().execute(runnable));
        watchDog.getProxy().register(BBSModClient.getTextures());
        watchDog.getProxy().register(BBSModClient.getModels());
        watchDog.getProxy().register(BBSModClient.getSounds());
        watchDog.getProxy().register(BBSModClient.getFormCategories());

        watchDog.start();
    }

    public static void stopWatchdog()
    {
        if (watchDog != null)
        {
            watchDog.stop();
            watchDog = null;
        }
    }

    public static void tick()
    {
        if (watchDog != null)
        {
            watchDog.getProxy().tick();
        }
    }

    public static long getAssetRevision()
    {
        return watchDog == null ? -1L : watchDog.getProxy().getRevision();
    }
}
