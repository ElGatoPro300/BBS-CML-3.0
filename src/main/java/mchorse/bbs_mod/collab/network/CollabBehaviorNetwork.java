package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Server-side network channels and handlers for behavior log queries,
 * Minecraft operator toggles, and log cleanup.
 */
public final class CollabBehaviorNetwork
{
    public static final Identifier CLIENT_BEHAVIOR_SNAPSHOT = new Identifier(BBSMod.MOD_ID, "collab_behavior_snapshot");
    public static final Identifier SERVER_BEHAVIOR_QUERY = new Identifier(BBSMod.MOD_ID, "collab_behavior_query");
    public static final Identifier SERVER_SET_OPERATOR = new Identifier(BBSMod.MOD_ID, "collab_set_operator");
    public static final Identifier SERVER_REMOVE_PLAYER_LOGS = new Identifier(BBSMod.MOD_ID, "collab_remove_player_logs");

    public static void registerServer()
    {

        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_BEHAVIOR_QUERY,
            (server, player, handler, buf, responder) -> handleBehaviorQuery(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_SET_OPERATOR,
            (server, player, handler, buf, responder) -> handleSetOperator(server, player, buf)
        );
        ServerPlayNetworking.registerGlobalReceiver(
            SERVER_REMOVE_PLAYER_LOGS,
            (server, player, handler, buf, responder) -> handleRemovePlayerLogs(server, player, buf)
        );
    }

    private static void handleBehaviorQuery(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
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

    private static void handleSetOperator(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (buf.readableBytes() < 17)
        {
            return;
        }

        UUID targetId = buf.readUuid();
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

    private static void handleRemovePlayerLogs(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (buf.readableBytes() < 16)
        {
            return;
        }

        UUID targetId = buf.readUuid();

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
