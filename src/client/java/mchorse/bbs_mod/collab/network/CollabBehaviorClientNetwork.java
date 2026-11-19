package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.behaviors.CollabBehaviorClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;

import java.util.UUID;

/**
 * Client-side receivers and C2S requests for behavior log queries and manager actions.
 */
public final class CollabBehaviorClientNetwork
{
    public static void registerClient()
    {
        ClientPlayNetworking.registerGlobalReceiver(
            CollabBehaviorNetwork.CLIENT_BEHAVIOR_SNAPSHOT,
            (client, handler, buf, responseSender) -> handleSnapshot(client, buf)
        );
    }

    public static void sendBehaviorQuery(long afterId, long version)
    {
        if (!ClientPlayNetworking.canSend(CollabBehaviorNetwork.SERVER_BEHAVIOR_QUERY))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeLong(afterId);
        buf.writeLong(version);

        ClientPlayNetworking.send(CollabBehaviorNetwork.SERVER_BEHAVIOR_QUERY, buf);
    }

    public static void sendSetOperator(UUID targetId, boolean op)
    {
        if (targetId == null || !ClientPlayNetworking.canSend(CollabBehaviorNetwork.SERVER_SET_OPERATOR))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeUuid(targetId);
        buf.writeBoolean(op);

        ClientPlayNetworking.send(CollabBehaviorNetwork.SERVER_SET_OPERATOR, buf);
    }

    public static void sendRemovePlayerLogs(UUID targetId)
    {
        if (targetId == null || !ClientPlayNetworking.canSend(CollabBehaviorNetwork.SERVER_REMOVE_PLAYER_LOGS))
        {
            return;
        }

        PacketByteBuf buf = PacketByteBufs.create();

        buf.writeUuid(targetId);

        ClientPlayNetworking.send(CollabBehaviorNetwork.SERVER_REMOVE_PLAYER_LOGS, buf);
    }

    private static void handleSnapshot(MinecraftClient client, PacketByteBuf buf)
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
