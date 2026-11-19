package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.permissions.BbsOpStore;
import mchorse.bbs_mod.data.types.MapType;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.UserCache;
import net.minecraft.util.WorldSavePath;

import com.mojang.authlib.GameProfile;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Server adapter orchestrating {@link BehaviorLogStore}, background periodic persistence,
 * and operator / BBS permission enrichment for behavior log queries.
 */
public final class BehaviorLogManager
{
    public static final String BYTES_KEY = BehaviorLogStore.BYTES_KEY;

    private static final int SAVE_PERIOD_SECONDS = 30;
    private static final int DEFAULT_LOG_LIMIT = 1000;

    private static final BehaviorLogStore STORE = new BehaviorLogStore();
    private static ScheduledExecutorService saver;

    public static synchronized void onServerStarted(MinecraftServer server)
    {
        if (server == null)
        {
            return;
        }

        Path path = server.getSavePath(WorldSavePath.ROOT).resolve("bbs").resolve("behaviors").resolve("behaviors.bin");

        STORE.load(path, getLimit());

        if (saver == null)
        {
            saver = Executors.newSingleThreadScheduledExecutor((runnable) ->
            {
                Thread thread = new Thread(runnable, "BBS-Collab-BehaviorSave");

                thread.setDaemon(true);

                return thread;
            });
            saver.scheduleWithFixedDelay(STORE::saveIfDirty, SAVE_PERIOD_SECONDS, SAVE_PERIOD_SECONDS, TimeUnit.SECONDS);
        }
    }

    public static synchronized void onServerStopping()
    {
        STORE.save();

        if (saver != null)
        {
            saver.shutdownNow();
            saver = null;
        }
    }

    public static synchronized void onServerStopped()
    {
        STORE.save();
        STORE.reset();
    }

    public static void onPlayerJoin(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return;
        }

        String name = player.getGameProfile() != null ? player.getGameProfile().name() : player.getName().getString();

        STORE.onPlayerJoin(player.getUuid(), name, System.currentTimeMillis());
    }

    public static void record(ServerPlayerEntity player, int type, int subType, String target, List<String> items, Map<String, String> extra)
    {
        if (player == null)
        {
            return;
        }

        String name = player.getGameProfile() != null ? player.getGameProfile().name() : player.getName().getString();

        STORE.record(player.getUuid(), name, System.currentTimeMillis(), type, subType, target, items, extra, getLimit());
    }

    public static void recordUnique(ServerPlayerEntity player, int type, int subType, String target, List<String> items, Map<String, String> extra)
    {
        if (player == null)
        {
            return;
        }

        String name = player.getGameProfile() != null ? player.getGameProfile().name() : player.getName().getString();

        STORE.recordUnique(player.getUuid(), name, System.currentTimeMillis(), type, subType, target, items, extra, getLimit());
    }

    public static boolean hasPendingRequest(String modelId)
    {
        return STORE.hasPendingRequest(modelId);
    }

    public static BehaviorEntry find(long id)
    {
        return STORE.find(id);
    }

    public static void bump()
    {
        STORE.bump();
    }

    public static int removePlayerLogs(UUID playerId)
    {
        return STORE.removePlayerLogs(playerId);
    }

    public static MapType query(MinecraftServer server, ServerPlayerEntity requester, long afterId, long clientVersion)
    {
        UUID requesterId = requester.getUuid();
        boolean requesterIsOp = isOperator(server, requester);
        boolean manager = isManager(server, requester);

        return STORE.buildQuerySnapshot(
            afterId,
            clientVersion,
            requesterIsOp,
            manager,
            (uuid) -> server.getPlayerManager().getPlayer(uuid) != null,
            (playerData) -> enrichPlayerData(server, playerData)
        );
    }

    public static boolean isOperator(MinecraftServer server, ServerPlayerEntity player)
    {
        return server != null && player != null && server.getPlayerManager().isOperator(new net.minecraft.server.PlayerConfigEntry(player.getGameProfile()));
    }

    public static boolean isOperator(MinecraftServer server, UUID playerId)
    {
        if (server == null || playerId == null)
        {
            return false;
        }

        ServerPlayerEntity online = server.getPlayerManager().getPlayer(playerId);

        if (online != null)
        {
            return server.getPlayerManager().isOperator(new net.minecraft.server.PlayerConfigEntry(online.getGameProfile()));
        }

        String name = STORE.findPlayerName(playerId);
        GameProfile profile = findProfile(server, name);

        return profile != null && server.getPlayerManager().isOperator(new net.minecraft.server.PlayerConfigEntry(profile));
    }

    public static boolean isManager(MinecraftServer server, ServerPlayerEntity player)
    {
        return isOperator(server, player) || BbsOpManager.getLevel(player) >= BbsOpStore.LEVEL_ADMIN;
    }

    public static boolean setOperator(MinecraftServer server, UUID targetId, boolean op)
    {
        if (server == null || targetId == null)
        {
            return false;
        }

        ServerPlayerEntity online = server.getPlayerManager().getPlayer(targetId);
        GameProfile profile = online != null ? online.getGameProfile() : findProfile(server, STORE.findPlayerName(targetId));

        if (profile == null)
        {
            return false;
        }

        net.minecraft.server.PlayerConfigEntry entry = new net.minecraft.server.PlayerConfigEntry(profile);
        boolean current = server.getPlayerManager().isOperator(entry);

        if (current != op)
        {
            if (op)
            {
                server.getPlayerManager().addToOperators(entry);
            }
            else
            {
                server.getPlayerManager().removeFromOperators(entry);
            }

            ServerPlayerEntity target = server.getPlayerManager().getPlayer(profile.id());

            if (target != null)
            {
                server.getCommandManager().sendCommandTree(target);
            }
        }

        STORE.bump();

        return true;
    }

    private static void enrichPlayerData(MinecraftServer server, MapType playerData)
    {
        String rawId = playerData.getString("id");

        if (rawId == null || rawId.isEmpty())
        {
            return;
        }

        try
        {
            UUID uuid = UUID.fromString(rawId);

            playerData.putBool("isOp", isOperator(server, uuid));
            playerData.putBool("offline", uuid.version() != 4);
            playerData.putInt("bbsop", BbsOpManager.getLevel(uuid));

            Set<BbsOpDomain> grants = BbsOpManager.getGrants(uuid);

            if (grants != null)
            {
                String joined = grants.stream().map((d) -> d.id).collect(Collectors.joining(","));

                playerData.putString("bbsopGrants", joined);
            }
        }
        catch (IllegalArgumentException ignored)
        {}
    }

    private static GameProfile findProfile(MinecraftServer server, String name)
    {
        if (server == null || name == null || name.isEmpty())
        {
            return null;
        }

        ServerPlayerEntity byName = server.getPlayerManager().getPlayer(name);

        if (byName != null)
        {
            return byName.getGameProfile();
        }

        return null;
    }

    private static int getLimit()
    {
        return BBSSettings.behaviorLogLimit == null ? DEFAULT_LOG_LIMIT : BBSSettings.behaviorLogLimit.get();
    }

    private BehaviorLogManager()
    {}
}
