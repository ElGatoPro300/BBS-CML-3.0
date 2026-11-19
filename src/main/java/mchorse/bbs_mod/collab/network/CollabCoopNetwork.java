package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.coop.CoopSession;
import mchorse.bbs_mod.collab.coop.CoopSessionManager;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server network channels, C2S packet receivers, and S2C packet senders for
 * cooperative recording sessions.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabCoopNetwork
{
    public static final Identifier SERVER_COOP_INVITE = new Identifier(BBSMod.MOD_ID, "collab_coop_invite_c2s");
    public static final Identifier SERVER_COOP_RESPOND = new Identifier(BBSMod.MOD_ID, "collab_coop_respond_c2s");
    public static final Identifier SERVER_COOP_PICK = new Identifier(BBSMod.MOD_ID, "collab_coop_pick_c2s");
    public static final Identifier SERVER_COOP_LEAVE = new Identifier(BBSMod.MOD_ID, "collab_coop_leave_c2s");
    public static final Identifier SERVER_COOP_START = new Identifier(BBSMod.MOD_ID, "collab_coop_start_c2s");
    public static final Identifier SERVER_COOP_CANCEL = new Identifier(BBSMod.MOD_ID, "collab_coop_cancel_c2s");
    public static final Identifier SERVER_COOP_MOUSE = new Identifier(BBSMod.MOD_ID, "collab_coop_mouse_c2s");

    public static final Identifier CLIENT_COOP_REQUEST = new Identifier(BBSMod.MOD_ID, "collab_coop_request");
    public static final Identifier CLIENT_COOP_REQUEST_CLOSED = new Identifier(BBSMod.MOD_ID, "collab_coop_request_closed");
    public static final Identifier CLIENT_COOP_ROOM = new Identifier(BBSMod.MOD_ID, "collab_coop_room");
    public static final Identifier CLIENT_COOP_END = new Identifier(BBSMod.MOD_ID, "collab_coop_end");
    public static final Identifier CLIENT_COOP_BEGIN = new Identifier(BBSMod.MOD_ID, "collab_coop_begin");
    public static final Identifier CLIENT_COOP_MOUSE = new Identifier(BBSMod.MOD_ID, "collab_coop_mouse");

    private static final int MAX_TARGETS = 32;

    public static void registerServer()
    {


        registerReceivers();
    }

    private static void registerReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(SERVER_COOP_INVITE, (server, player, handler, buf, responder) ->
        {
            String filmId = buf.readString(256);
            int count = buf.readInt();

            if (count < 0 || count > MAX_TARGETS)
            {
                return;
            }

            List<UUID> targets = new ArrayList<>(count);

            for (int i = 0; i < count; i++)
            {
                targets.add(buf.readUuid());
            }

            ServerPlayerEntity host = player;

            server.execute(() -> CoopSessionManager.invite(server, host, filmId, targets));
        });

        ServerPlayNetworking.registerGlobalReceiver(SERVER_COOP_RESPOND, (server, player, handler, buf, responder) ->
        {

            CollabFilmNetwork.crusher(player).receive(buf, (bytes, header) ->
            {
                long sessionId = header.readLong();
                boolean accept = header.readBoolean();
                String sentBranch = header.isReadable() ? header.readString(256) : "";
                MapType incomingFilm = CollabCommitNetwork.readFilmPayload(bytes);

                server.execute(() -> CoopSessionManager.respond(server, player, sessionId, accept, incomingFilm, sentBranch));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(SERVER_COOP_PICK, (server, player, handler, buf, responder) ->
        {
            long sessionId = buf.readLong();
            int index = buf.readInt();

            server.execute(() -> CoopSessionManager.pick(server, player, sessionId, index));
        });

        ServerPlayNetworking.registerGlobalReceiver(SERVER_COOP_LEAVE, (server, player, handler, buf, responder) ->
        {
            long sessionId = buf.readLong();

            server.execute(() -> CoopSessionManager.leave(server, player, sessionId));
        });

        ServerPlayNetworking.registerGlobalReceiver(SERVER_COOP_START, (server, player, handler, buf, responder) ->
        {
            long sessionId = buf.readLong();

            server.execute(() -> CoopSessionManager.start(server, player, sessionId));
        });

        ServerPlayNetworking.registerGlobalReceiver(SERVER_COOP_CANCEL, (server, player, handler, buf, responder) ->
        {
            long sessionId = buf.readLong();

            server.execute(() -> CoopSessionManager.hostCancel(server, player, sessionId));
        });

        ServerPlayNetworking.registerGlobalReceiver(SERVER_COOP_MOUSE, (server, player, handler, buf, responder) ->
        {
            long sessionId = buf.readLong();
            float nx = buf.readFloat();
            float ny = buf.readFloat();

            server.execute(() -> CoopSessionManager.relayMouse(server, player, sessionId, nx, ny));
        });
    }

    public static void sendRequest(ServerPlayerEntity player, CoopSession session, String hostName, long remainingMs)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeLong(session.id);
        out.writeUuid(session.host);
        out.writeString(hostName, 256);
        out.writeString(session.filmId, 256);
        out.writeLong(remainingMs);
        out.writeString(session.branch == null ? "" : session.branch, 256);
        CollabFilmNetwork.send(player, CLIENT_COOP_REQUEST, out);
    }

    public static void sendRoom(ServerPlayerEntity player, CoopSession session, List<String> labels)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeLong(session.id);
        out.writeByte(session.wirePhase());
        out.writeString(session.filmId, 256);
        out.writeUuid(session.host);
        out.writeInt(labels.size());

        for (String label : labels)
        {
            out.writeString(label, 256);
        }

        out.writeInt(session.members.size());

        for (CoopSession.Member member : session.members.values())
        {
            out.writeUuid(member.uuid);
            out.writeString(member.name, 256);
            out.writeInt(member.pick);
        }

        CollabFilmNetwork.send(player, CLIENT_COOP_ROOM, out);
    }

    public static void sendBegin(ServerPlayerEntity player, long sessionId, String filmId, int replayIndex)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeLong(sessionId);
        out.writeString(filmId, 256);
        out.writeInt(replayIndex);
        CollabFilmNetwork.send(player, CLIENT_COOP_BEGIN, out);
    }

    public static void sendEnd(ServerPlayerEntity player, long sessionId, int reason)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeLong(sessionId);
        out.writeByte((byte) reason);
        CollabFilmNetwork.send(player, CLIENT_COOP_END, out);
    }

    public static void sendMouse(ServerPlayerEntity player, long sessionId, UUID senderId, float nx, float ny)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeLong(sessionId);
        out.writeUuid(senderId);
        out.writeFloat(nx);
        out.writeFloat(ny);
        CollabFilmNetwork.send(player, CLIENT_COOP_MOUSE, out);
    }

    private CollabCoopNetwork()
    {}
}
