package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.coop.CoopSession;
import mchorse.bbs_mod.collab.coop.CoopSessionManager;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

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
    public static final ResourceLocation SERVER_COOP_INVITE = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_invite_c2s");
    public static final ResourceLocation SERVER_COOP_RESPOND = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_respond_c2s");
    public static final ResourceLocation SERVER_COOP_PICK = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_pick_c2s");
    public static final ResourceLocation SERVER_COOP_LEAVE = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_leave_c2s");
    public static final ResourceLocation SERVER_COOP_START = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_start_c2s");
    public static final ResourceLocation SERVER_COOP_CANCEL = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_cancel_c2s");
    public static final ResourceLocation SERVER_COOP_MOUSE = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_mouse_c2s");

    public static final ResourceLocation CLIENT_COOP_REQUEST = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_request");
    public static final ResourceLocation CLIENT_COOP_REQUEST_CLOSED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_request_closed");
    public static final ResourceLocation CLIENT_COOP_ROOM = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_room");
    public static final ResourceLocation CLIENT_COOP_END = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_end");
    public static final ResourceLocation CLIENT_COOP_BEGIN = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_begin");
    public static final ResourceLocation CLIENT_COOP_MOUSE = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_coop_mouse");

    private static final int MAX_TARGETS = 32;

    public static void registerServer()
    {
        ServerNetwork.registerS2C(CLIENT_COOP_REQUEST);
        ServerNetwork.registerS2C(CLIENT_COOP_REQUEST_CLOSED);
        ServerNetwork.registerS2C(CLIENT_COOP_ROOM);
        ServerNetwork.registerS2C(CLIENT_COOP_END);
        ServerNetwork.registerS2C(CLIENT_COOP_BEGIN);
        ServerNetwork.registerS2C(CLIENT_COOP_MOUSE);

        ServerNetwork.registerC2S(SERVER_COOP_INVITE);
        ServerNetwork.registerC2S(SERVER_COOP_RESPOND);
        ServerNetwork.registerC2S(SERVER_COOP_PICK);
        ServerNetwork.registerC2S(SERVER_COOP_LEAVE);
        ServerNetwork.registerC2S(SERVER_COOP_START);
        ServerNetwork.registerC2S(SERVER_COOP_CANCEL);
        ServerNetwork.registerC2S(SERVER_COOP_MOUSE);

        registerReceivers();
    }

    private static void registerReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_COOP_INVITE), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            String filmId = buf.readUtf(256);
            int count = buf.readInt();

            if (count < 0 || count > MAX_TARGETS)
            {
                return;
            }

            List<UUID> targets = new ArrayList<>(count);

            for (int i = 0; i < count; i++)
            {
                targets.add(buf.readUUID());
            }

            ServerPlayer host = context.player();
            MinecraftServer server = context.server();

            server.execute(() -> CoopSessionManager.invite(server, host, filmId, targets));
        });

        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_COOP_RESPOND), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            CollabFilmNetwork.crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                long sessionId = header.readLong();
                boolean accept = header.readBoolean();
                String sentBranch = header.isReadable() ? header.readUtf(256) : "";
                MapType incomingFilm = CollabCommitNetwork.readFilmPayload(bytes);

                server.execute(() -> CoopSessionManager.respond(server, player, sessionId, accept, incomingFilm, sentBranch));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_COOP_PICK), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long sessionId = buf.readLong();
            int index = buf.readInt();
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            server.execute(() -> CoopSessionManager.pick(server, player, sessionId, index));
        });

        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_COOP_LEAVE), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long sessionId = buf.readLong();
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            server.execute(() -> CoopSessionManager.leave(server, player, sessionId));
        });

        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_COOP_START), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long sessionId = buf.readLong();
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            server.execute(() -> CoopSessionManager.start(server, player, sessionId));
        });

        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_COOP_CANCEL), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long sessionId = buf.readLong();
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            server.execute(() -> CoopSessionManager.hostCancel(server, player, sessionId));
        });

        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_COOP_MOUSE), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            long sessionId = buf.readLong();
            float nx = buf.readFloat();
            float ny = buf.readFloat();
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            server.execute(() -> CoopSessionManager.relayMouse(server, player, sessionId, nx, ny));
        });
    }

    public static void sendRequest(ServerPlayer player, CoopSession session, String hostName, long remainingMs)
    {
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeLong(session.id);
        out.writeUUID(session.host);
        out.writeUtf(hostName, 256);
        out.writeUtf(session.filmId, 256);
        out.writeLong(remainingMs);
        out.writeUtf(session.branch == null ? "" : session.branch, 256);
        CollabFilmNetwork.send(player, CLIENT_COOP_REQUEST, out);
    }

    public static void sendRoom(ServerPlayer player, CoopSession session, List<String> labels)
    {
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeLong(session.id);
        out.writeByte(session.wirePhase());
        out.writeUtf(session.filmId, 256);
        out.writeUUID(session.host);
        out.writeInt(labels.size());

        for (String label : labels)
        {
            out.writeUtf(label, 256);
        }

        out.writeInt(session.members.size());

        for (CoopSession.Member member : session.members.values())
        {
            out.writeUUID(member.uuid);
            out.writeUtf(member.name, 256);
            out.writeInt(member.pick);
        }

        CollabFilmNetwork.send(player, CLIENT_COOP_ROOM, out);
    }

    public static void sendBegin(ServerPlayer player, long sessionId, String filmId, int replayIndex)
    {
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeLong(sessionId);
        out.writeUtf(filmId, 256);
        out.writeInt(replayIndex);
        CollabFilmNetwork.send(player, CLIENT_COOP_BEGIN, out);
    }

    public static void sendEnd(ServerPlayer player, long sessionId, int reason)
    {
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeLong(sessionId);
        out.writeByte((byte) reason);
        CollabFilmNetwork.send(player, CLIENT_COOP_END, out);
    }

    public static void sendMouse(ServerPlayer player, long sessionId, UUID senderId, float nx, float ny)
    {
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeLong(sessionId);
        out.writeUUID(senderId);
        out.writeFloat(nx);
        out.writeFloat(ny);
        CollabFilmNetwork.send(player, CLIENT_COOP_MOUSE, out);
    }

    private CollabCoopNetwork()
    {}
}
