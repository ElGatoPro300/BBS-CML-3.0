package mchorse.bbs_mod.api.client.multiplayer;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.client.events.ClientSessionChangedEvent;
import mchorse.bbs_mod.api.multiplayer.SessionMode;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.storage.ClientServerFilmStorage;

import net.minecraft.client.MinecraftClient;

/**
 * Public client-side facade for inspecting the active multiplayer/storage session mode.
 */
public final class ClientSessionApi
{
    public static SessionMode getMode()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null || client.getNetworkHandler() == null)
        {
            return SessionMode.DISCONNECTED;
        }

        if (client.isIntegratedServerRunning())
        {
            return SessionMode.SINGLEPLAYER;
        }

        return ClientNetwork.isIsBBSModOnServer()
            ? SessionMode.BBS_SERVER
            : SessionMode.LOCAL_VANILLA_SERVER;
    }

    public static boolean isBbsServer()
    {
        return getMode() == SessionMode.BBS_SERVER;
    }

    public static boolean isLocalServerMode()
    {
        return getMode() == SessionMode.LOCAL_VANILLA_SERVER;
    }

    public static String getServerStorageKey()
    {
        return isLocalServerMode() ? ClientServerFilmStorage.getCurrentServerKey() : "";
    }

    public static void notifySessionChanged()
    {
        SessionMode mode = getMode();
        String key = mode == SessionMode.LOCAL_VANILLA_SERVER ? ClientServerFilmStorage.getCurrentServerKey() : "";

        BBSMod.events.post(new ClientSessionChangedEvent(mode, key));
    }

    private ClientSessionApi()
    {}
}
