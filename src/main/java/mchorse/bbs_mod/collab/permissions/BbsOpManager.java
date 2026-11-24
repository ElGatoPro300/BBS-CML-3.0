package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.network.CollabPermissionNetwork;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.PermissionUtils;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerConfigEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;

import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

/**
 * Server adapter bridging {@link BbsOpStore} to Minecraft world lifecycle, host auto-promotion,
 * server packet guards, and client permission synchronization.
 */
public final class BbsOpManager
{
    private static final BbsOpStore STORE = new BbsOpStore();

    public static void onServerStarted(MinecraftServer server)
    {
        if (server == null)
        {
            return;
        }

        Path path = server.getSavePath(WorldSavePath.ROOT).resolve("bbs").resolve("bbsop.json");

        STORE.load(path);
    }

    public static void onServerStopping(MinecraftServer server)
    {
        STORE.save();
    }

    public static void onServerStopped()
    {
        STORE.save();
        STORE.reset();
    }

    public static void onPlayerJoin(MinecraftServer server, ServerPlayerEntity player)
    {
        if (server == null || player == null)
        {
            return;
        }

        UUID uuid = player.getUuid();

        if (!STORE.hasExplicitEntry(uuid) && server.isHost(new PlayerConfigEntry(player.getGameProfile())))
        {
            STORE.setLevel(uuid, BbsOpStore.LEVEL_ADMIN);
        }

        syncToPlayer(player);
        ServerNetwork.sendCheatsPermission(player, PermissionUtils.arePanelsAllowed(server, player));
    }

    public static boolean isActive()
    {
        return STORE.isActive();
    }

    public static int getLevel(UUID uuid)
    {
        return STORE.getLevel(uuid);
    }

    public static int getLevel(ServerPlayerEntity player)
    {
        return player == null ? BbsOpStore.LEVEL_VIEW_ONLY : STORE.getLevel(player.getUuid());
    }

    public static boolean isPanelAllowed(ServerPlayerEntity player)
    {
        return player != null && getLevel(player) >= BbsOpStore.LEVEL_EDITOR;
    }

    public static boolean canEdit(ServerPlayerEntity player, BbsOpDomain domain)
    {
        if (player == null)
        {
            return false;
        }

        return !STORE.isActive() || STORE.canEdit(player.getUuid(), domain);
    }

    public static Set<BbsOpDomain> getGrants(UUID uuid)
    {
        return STORE.getWhitelist(uuid);
    }

    public static void setLevel(MinecraftServer server, UUID uuid, int level)
    {
        STORE.setLevel(uuid, level);
        BehaviorLogManager.bump();
        syncAll(server);
    }

    public static void setGrant(MinecraftServer server, UUID uuid, BbsOpDomain domain, boolean allow)
    {
        STORE.setGrant(uuid, domain, allow);
        BehaviorLogManager.bump();
        syncAll(server);
    }

    public static void resetGrants(MinecraftServer server, UUID uuid)
    {
        STORE.resetGrants(uuid);
        BehaviorLogManager.bump();
        syncAll(server);
    }

    public static void syncToPlayer(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return;
        }

        UUID uuid = player.getUuid();
        int level = STORE.getLevel(uuid);
        Set<BbsOpDomain> whitelist = STORE.getWhitelist(uuid);

        CollabPermissionNetwork.sendBbsOpSync(player, level, whitelist);
    }

    public static void syncAll(MinecraftServer server)
    {
        if (server == null)
        {
            return;
        }

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
        {
            syncToPlayer(player);
            ServerNetwork.sendCheatsPermission(player, PermissionUtils.arePanelsAllowed(server, player));
        }
    }

    private BbsOpManager()
    {}
}
