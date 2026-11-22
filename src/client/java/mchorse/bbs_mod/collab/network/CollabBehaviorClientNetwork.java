package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.behaviors.CollabBehaviorClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;

import io.netty.buffer.Unpooled;

import java.util.UUID;

/**
 * Client-side receivers and C2S requests for behavior log queries and manager actions.
 */
public final class CollabBehaviorClientNetwork
{
    public static void registerClient()
    {
        ClientPlayNetworking.registerGlobalReceiver(
            ServerNetwork.idFor(CollabBehaviorNetwork.CLIENT_BEHAVIOR_SNAPSHOT),
            (payload, context) -> handleSnapshot(context.client(), payload.asPacketByteBuf())
        );
    }

    public static void sendBehaviorQuery(long afterId, long version)
    {
        if (!ClientPlayNetworking.canSend(ServerNetwork.idFor(CollabBehaviorNetwork.SERVER_BEHAVIOR_QUERY)))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(afterId);
        buf.writeLong(version);

        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabBehaviorNetwork.SERVER_BEHAVIOR_QUERY)));
    }

    public static void sendSetOperator(UUID targetId, boolean op)
    {
        if (targetId == null || !ClientPlayNetworking.canSend(ServerNetwork.idFor(CollabBehaviorNetwork.SERVER_SET_OPERATOR)))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUUID(targetId);
        buf.writeBoolean(op);

        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabBehaviorNetwork.SERVER_SET_OPERATOR)));
    }

    public static void sendRemovePlayerLogs(UUID targetId)
    {
        if (targetId == null || !ClientPlayNetworking.canSend(ServerNetwork.idFor(CollabBehaviorNetwork.SERVER_REMOVE_PLAYER_LOGS)))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUUID(targetId);

        ClientPlayNetworking.send(ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(CollabBehaviorNetwork.SERVER_REMOVE_PLAYER_LOGS)));
    }

    private static void handleSnapshot(Minecraft client, FriendlyByteBuf buf)
    {
        ClientNetwork.receiveCrushed(buf, (bytes, packetBuf) ->
        {
            if (bytes == null)
            {
                return;
            }

            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data != null && data.isMap())
            {
                client.execute(() -> CollabBehaviorClient.applySnapshot(data.asMap()));
            }
        });
    }

    private CollabBehaviorClientNetwork()
    {}
}
