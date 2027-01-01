package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.behaviors.CollabBehaviorClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.platform.ClientPackets;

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
        ClientPackets.receive(
            CollabBehaviorNetwork.CLIENT_BEHAVIOR_SNAPSHOT,
            (client, buf) -> handleSnapshot(client, buf)
        );
    }

    public static void sendBehaviorQuery(long afterId, long version)
    {
        if (!ClientPackets.canSend(CollabBehaviorNetwork.SERVER_BEHAVIOR_QUERY))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(afterId);
        buf.writeLong(version);

        ClientPackets.send(CollabBehaviorNetwork.SERVER_BEHAVIOR_QUERY, buf);
    }

    public static void sendSetOperator(UUID targetId, boolean op)
    {
        if (targetId == null || !ClientPackets.canSend(CollabBehaviorNetwork.SERVER_SET_OPERATOR))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUUID(targetId);
        buf.writeBoolean(op);

        ClientPackets.send(CollabBehaviorNetwork.SERVER_SET_OPERATOR, buf);
    }

    public static void sendRemovePlayerLogs(UUID targetId)
    {
        if (targetId == null || !ClientPackets.canSend(CollabBehaviorNetwork.SERVER_REMOVE_PLAYER_LOGS))
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUUID(targetId);

        ClientPackets.send(CollabBehaviorNetwork.SERVER_REMOVE_PLAYER_LOGS, buf);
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
