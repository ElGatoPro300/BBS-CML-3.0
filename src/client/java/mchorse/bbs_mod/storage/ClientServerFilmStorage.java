package mchorse.bbs_mod.storage;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmManager;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.utils.repos.FolderManagerRepository;
import mchorse.bbs_mod.utils.repos.IRepository;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ServerInfo;

import java.io.File;
import java.net.SocketAddress;

/**
 * Client adapter resolving isolated local film storage ({@code data/servers/<key>/films})
 * when connected to a multiplayer server that does not have BBS installed.
 */
public final class ClientServerFilmStorage
{
    private static String cachedKey;
    private static IRepository<Film> cachedRepository;

    public static boolean isLocalServerMode()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null || client.getNetworkHandler() == null)
        {
            return false;
        }

        return !client.isIntegratedServerRunning() && !ClientNetwork.isIsBBSModOnServer();
    }

    public static String getCurrentServerKey()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null)
        {
            return ServerStorageKey.DEFAULT_KEY;
        }

        ServerInfo entry = client.getCurrentServerEntry();

        if (entry != null)
        {
            return ServerStorageKey.fromAddress(entry.address, entry.name);
        }

        ClientPlayNetworkHandler handler = client.getNetworkHandler();

        if (handler != null && handler.getConnection() != null)
        {
            SocketAddress remote = handler.getConnection().getAddress();

            if (remote != null)
            {
                return ServerStorageKey.fromAddress(remote.toString(), null);
            }
        }

        return ServerStorageKey.DEFAULT_KEY;
    }

    public static String getDisplayServerLabel()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client != null)
        {
            ServerInfo entry = client.getCurrentServerEntry();

            if (entry != null)
            {
                if (entry.address != null && !entry.address.trim().isEmpty())
                {
                    return entry.address.trim();
                }

                if (entry.name != null && !entry.name.trim().isEmpty())
                {
                    return entry.name.trim();
                }
            }
        }

        return getCurrentServerKey();
    }

    public static synchronized IRepository<Film> getRepository()
    {
        String key = getCurrentServerKey();

        if (cachedRepository == null || !key.equals(cachedKey))
        {
            cachedKey = key;
            cachedRepository = new FolderManagerRepository<>(new FilmManager(() -> getServerFilmsFolder(key)));
        }

        return cachedRepository;
    }

    public static File getServerFilmsFolder(String serverKey)
    {
        File base = BBSMod.getAssetsFolder().getParentFile();
        File servers = new File(base, "data/servers");

        return new File(new File(servers, serverKey), "films");
    }

    public static synchronized void reset()
    {
        cachedKey = null;
        cachedRepository = null;
    }

    private ClientServerFilmStorage()
    {}
}
