package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.ServerPackets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Server-side network channels and handlers for behavior log queries,
 * Minecraft operator toggles, and log cleanup.
 */
public final class CollabBehaviorNetwork
{
    public static final ResourceLocation CLIENT_BEHAVIOR_SNAPSHOT = Ids.of(BBSMod.MOD_ID, "collab_behavior_snapshot");
    public static final ResourceLocation SERVER_BEHAVIOR_QUERY = Ids.of(BBSMod.MOD_ID, "collab_behavior_query");
    public static final ResourceLocation SERVER_SET_OPERATOR = Ids.of(BBSMod.MOD_ID, "collab_set_operator");
    public static final ResourceLocation SERVER_REMOVE_PLAYER_LOGS = Ids.of(BBSMod.MOD_ID, "collab_remove_player_logs");

    public static void registerServer()
    {
        ServerPackets.registerS2C(CLIENT_BEHAVIOR_SNAPSHOT);
        ServerPackets.registerC2S(SERVER_BEHAVIOR_QUERY);
        ServerPackets.registerC2S(SERVER_SET_OPERATOR);
        ServerPackets.registerC2S(SERVER_REMOVE_PLAYER_LOGS);

        ServerPackets.receive(
            SERVER_BEHAVIOR_QUERY,
            (server, player, buf) -> handleBehaviorQuery(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_SET_OPERATOR,
            (server, player, buf) -> handleSetOperator(server, player, buf)
        );
        ServerPackets.receive(
            SERVER_REMOVE_PLAYER_LOGS,
            (server, player, buf) -> handleRemovePlayerLogs(server, player, buf)
        );
    }

    private static void handleBehaviorQuery(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (buf.readableBytes() < 16)
        {
            return;
        }

        long afterId = buf.readLong();
        long clientVersion = buf.readLong();

        server.execute(() ->
        {
            MapType snapshot = BehaviorLogManager.query(server, player, afterId, clientVersion);

            ServerNetwork.sendCrushed(player, CLIENT_BEHAVIOR_SNAPSHOT, snapshot, null);
        });
    }

    private static void handleSetOperator(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (buf.readableBytes() < 17)
        {
            return;
        }

        UUID targetId = buf.readUUID();
        boolean op = buf.readBoolean();

        server.execute(() ->
        {
            if (!BehaviorLogManager.isOperator(server, player))
            {
                return;
            }

            if (BehaviorLogManager.setOperator(server, targetId, op))
            {
                BbsOpManager.syncAll(server);
            }
        });
    }

    private static void handleRemovePlayerLogs(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (buf.readableBytes() < 16)
        {
            return;
        }

        UUID targetId = buf.readUUID();

        server.execute(() ->
        {
            if (!BehaviorLogManager.isManager(server, player))
            {
                return;
            }

            BehaviorLogManager.removePlayerLogs(targetId);
        });
    }

    private CollabBehaviorNetwork()
    {}
}
