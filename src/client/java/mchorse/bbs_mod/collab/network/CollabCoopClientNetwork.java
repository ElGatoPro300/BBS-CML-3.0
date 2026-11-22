package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.coop.CoopSession;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Client network registry and senders for cooperative recording invitations,
 * picking room updates, mouse relays, and remote recording launch.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
@Environment(EnvType.CLIENT)
public final class CollabCoopClientNetwork
{
    private static volatile long lastMouseSentMs;

    public static void registerClient()
    {
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCoopNetwork.CLIENT_COOP_REQUEST), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long id = buf.readLong();
            UUID host = buf.readUUID();
            String hostName = buf.readUtf(256);
            String filmId = buf.readUtf(256);
            long durationMs = buf.readLong();
            String hostBranch = buf.isReadable() ? buf.readUtf(256) : "";

            context.client().execute(() -> CoopSessionClient.handleRequest(id, host, hostName, filmId, durationMs, hostBranch));
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCoopNetwork.CLIENT_COOP_REQUEST_CLOSED), (payload, context) ->
        {
            long id = payload.asPacketByteBuf().readLong();

            context.client().execute(() -> CoopSessionClient.handleRequestClosed(id));
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCoopNetwork.CLIENT_COOP_ROOM), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long id = buf.readLong();
            int phase = buf.readByte();
            String filmId = buf.readUtf(256);
            UUID host = buf.readUUID();
            int labelCount = buf.readInt();
            List<String> labels = new ArrayList<>(labelCount);

            for (int i = 0; i < labelCount; i++)
            {
                labels.add(buf.readUtf(256));
            }

            int memberCount = buf.readInt();
            List<CoopSessionClient.RoomMember> members = new ArrayList<>(memberCount);

            for (int i = 0; i < memberCount; i++)
            {
                members.add(new CoopSessionClient.RoomMember(buf.readUUID(), buf.readUtf(256), buf.readInt()));
            }

            context.client().execute(() -> CoopSessionClient.handleRoom(id, phase, filmId, host, labels, members));
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCoopNetwork.CLIENT_COOP_END), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long id = buf.readLong();
            int reason = buf.readByte();

            context.client().execute(() -> CoopSessionClient.handleEnd(id, reason));
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCoopNetwork.CLIENT_COOP_MOUSE), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long id = buf.readLong();
            UUID uuid = buf.readUUID();
            float nx = buf.readFloat();
            float ny = buf.readFloat();

            context.client().execute(() -> CoopSessionClient.handleMouse(id, uuid, nx, ny));
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCoopNetwork.CLIENT_COOP_BEGIN), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long id = buf.readLong();
            String filmId = buf.readUtf(256);
            int replayIndex = buf.readInt();

            context.client().execute(() -> CoopSessionClient.handleBegin(id, filmId, replayIndex));
        });
    }

    public static void sendInvite(String filmId, List<UUID> targets)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || targets == null || targets.isEmpty())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId, 256);
        buf.writeInt(targets.size());

        for (UUID target : targets)
        {
            buf.writeUUID(target);
        }

        send(CollabCoopNetwork.SERVER_COOP_INVITE, buf);
    }

    public static void sendRespond(long sessionId, boolean accept, Film filmToCommit, String branch)
    {
        if (!CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null)
        {
            return;
        }

        BaseType payload = filmToCommit == null ? new MapType() : filmToCommit.toData();
        String branchValue = branch == null ? "" : branch;

        CollabFilmClientNetwork.crusher().send((Player) mc.player, CollabCoopNetwork.SERVER_COOP_RESPOND, payload, (buf) ->
        {
            buf.writeLong(sessionId);
            buf.writeBoolean(accept);
            buf.writeUtf(branchValue, 256);
        });
    }

    public static void sendPick(long sessionId, int index)
    {
        if (!CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(sessionId);
        buf.writeInt(index);
        send(CollabCoopNetwork.SERVER_COOP_PICK, buf);
    }

    public static void sendLeave(long sessionId)
    {
        if (!CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(sessionId);
        send(CollabCoopNetwork.SERVER_COOP_LEAVE, buf);
    }

    public static void sendStart(long sessionId)
    {
        if (!CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(sessionId);
        send(CollabCoopNetwork.SERVER_COOP_START, buf);
    }

    public static void sendCancel(long sessionId)
    {
        if (!CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(sessionId);
        send(CollabCoopNetwork.SERVER_COOP_CANCEL, buf);
    }

    public static void sendMouseThrottled(long sessionId, float nx, float ny)
    {
        long now = System.currentTimeMillis();

        if (now - lastMouseSentMs < 100L || !CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        lastMouseSentMs = now;

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeLong(sessionId);
        buf.writeFloat(nx);
        buf.writeFloat(ny);
        send(CollabCoopNetwork.SERVER_COOP_MOUSE, buf);
    }

    public static void sendRespond(long sessionId, boolean accept)
    {
        sendRespond(sessionId, accept, null, "");
    }

    public static boolean isConnected()
    {
        return CollabFilmClientNetwork.isConnected();
    }

    public static String branchOf(String filmId)
    {
        return CollabFilmCache.getFilmBranch(filmId);
    }

    public static int phaseRecordingConstant()
    {
        return CoopSession.PHASE_RECORDING;
    }

    private static void send(Identifier channel, FriendlyByteBuf buf)
    {
        CollabFilmClientNetwork.send(channel, buf);
    }

    private CollabCoopClientNetwork()
    {}
}
