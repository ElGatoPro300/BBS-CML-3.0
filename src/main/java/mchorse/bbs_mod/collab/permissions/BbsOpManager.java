package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.network.CollabPermissionNetwork;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.PermissionUtils;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.storage.LevelResource;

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

        Path path = server.getWorldPath(LevelResource.ROOT).resolve("bbs").resolve("bbsop.json");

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

    public static void onPlayerJoin(MinecraftServer server, ServerPlayer player)
    {
        if (server == null || player == null)
        {
            return;
        }

        UUID uuid = player.getUUID();

        if (!STORE.hasExplicitEntry(uuid) && server.isSingleplayerOwner(new NameAndId(player.getGameProfile())))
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

    public static int getLevel(ServerPlayer player)
    {
        return player == null ? BbsOpStore.LEVEL_VIEW_ONLY : STORE.getLevel(player.getUUID());
    }

    public static boolean isPanelAllowed(ServerPlayer player)
    {
        return player != null && getLevel(player) >= BbsOpStore.LEVEL_EDITOR;
    }

    public static boolean canEdit(ServerPlayer player, BbsOpDomain domain)
    {
        if (player == null)
        {
            return false;
        }

        return !STORE.isActive() || STORE.canEdit(player.getUUID(), domain);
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

    public static void syncToPlayer(ServerPlayer player)
    {
        if (player == null)
        {
            return;
        }

        UUID uuid = player.getUUID();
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

        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            syncToPlayer(player);
            ServerNetwork.sendCheatsPermission(player, PermissionUtils.arePanelsAllowed(server, player));
        }
    }

    private BbsOpManager()
    {}
}
