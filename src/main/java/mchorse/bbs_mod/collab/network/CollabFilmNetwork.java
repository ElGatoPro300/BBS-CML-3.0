package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabUndoServer;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Server-side network registry and packet router for live film presence, delta/save sync,
 * optimistic undo/redo, active-editor snapshots, and recording merges.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabFilmNetwork
{
    public static final Identifier CLIENT_PLAYER_COLOR = Identifier.of(BBSMod.MOD_ID, "collab_player_color");
    public static final Identifier CLIENT_CURSOR_POSITION = Identifier.of(BBSMod.MOD_ID, "collab_cursor_position");
    public static final Identifier CLIENT_FILM_SELECTIONS = Identifier.of(BBSMod.MOD_ID, "collab_film_selections");
    public static final Identifier CLIENT_REPLAY_SELECTIONS = Identifier.of(BBSMod.MOD_ID, "collab_replay_selections");
    public static final Identifier CLIENT_REPLAY_FORM_LOCK = Identifier.of(BBSMod.MOD_ID, "collab_replay_form_lock");
    public static final Identifier CLIENT_REPLAY_SWAP = Identifier.of(BBSMod.MOD_ID, "collab_replay_swap");
    public static final Identifier CLIENT_FILM_SAVED_SYNC = Identifier.of(BBSMod.MOD_ID, "collab_film_saved_sync");
    public static final Identifier CLIENT_FILM_DATA_SYNC = Identifier.of(BBSMod.MOD_ID, "collab_film_data_sync");
    public static final Identifier CLIENT_UNDO_REJECTED = Identifier.of(BBSMod.MOD_ID, "collab_undo_rejected");
    public static final Identifier CLIENT_FILM_DELETED = Identifier.of(BBSMod.MOD_ID, "collab_film_deleted");
    public static final Identifier CLIENT_FILM_RENAMED = Identifier.of(BBSMod.MOD_ID, "collab_film_renamed");
    public static final Identifier CLIENT_FILM_LIST_CHANGED = Identifier.of(BBSMod.MOD_ID, "collab_film_list_changed");
    public static final Identifier CLIENT_FILM_JOIN_SOURCE_REQUEST = Identifier.of(BBSMod.MOD_ID, "collab_film_join_source_request");

    public static final Identifier SERVER_CURSOR_POSITION = Identifier.of(BBSMod.MOD_ID, "collab_cursor_position_c2s");
    public static final Identifier SERVER_FILM_SELECTION = Identifier.of(BBSMod.MOD_ID, "collab_film_selection_c2s");
    public static final Identifier SERVER_REPLAY_SELECTION = Identifier.of(BBSMod.MOD_ID, "collab_replay_selection_c2s");
    public static final Identifier SERVER_REPLAY_FORM_LOCK = Identifier.of(BBSMod.MOD_ID, "collab_replay_form_lock_c2s");
    public static final Identifier SERVER_REPLAY_SWAP = Identifier.of(BBSMod.MOD_ID, "collab_replay_swap_c2s");
    public static final Identifier SERVER_FILM_SCREEN = Identifier.of(BBSMod.MOD_ID, "collab_film_screen_c2s");
    public static final Identifier SERVER_FILM_INVENTORY = Identifier.of(BBSMod.MOD_ID, "collab_film_inventory_c2s");
    public static final Identifier SERVER_FILM_SAVE_SYNC = Identifier.of(BBSMod.MOD_ID, "collab_film_save_sync_c2s");
    public static final Identifier SERVER_FILM_DATA_SYNC = Identifier.of(BBSMod.MOD_ID, "collab_film_data_sync_c2s");
    public static final Identifier SERVER_UNDO_SYNC = Identifier.of(BBSMod.MOD_ID, "collab_undo_sync_c2s");
    public static final Identifier SERVER_FILM_DELETED = Identifier.of(BBSMod.MOD_ID, "collab_film_deleted_c2s");
    public static final Identifier SERVER_FILM_RENAMED = Identifier.of(BBSMod.MOD_ID, "collab_film_renamed_c2s");
    public static final Identifier SERVER_FILM_LIST_CHANGED = Identifier.of(BBSMod.MOD_ID, "collab_film_list_changed_c2s");
    public static final Identifier SERVER_FILM_JOIN_REQUEST = Identifier.of(BBSMod.MOD_ID, "collab_film_join_request_c2s");
    public static final Identifier SERVER_FILM_JOIN_SNAPSHOT = Identifier.of(BBSMod.MOD_ID, "collab_film_join_snapshot_c2s");
    public static final Identifier SERVER_FILM_LEAVE_SNAPSHOT = Identifier.of(BBSMod.MOD_ID, "collab_film_leave_snapshot_c2s");
    public static final Identifier SERVER_FILM_STRUCTURE_SNAPSHOT = Identifier.of(BBSMod.MOD_ID, "collab_film_structure_snapshot_c2s");
    public static final Identifier SERVER_RECORDING_BASELINE_SNAPSHOT = Identifier.of(BBSMod.MOD_ID, "collab_recording_baseline_c2s");
    public static final Identifier SERVER_RECORDING_FINISHED = Identifier.of(BBSMod.MOD_ID, "collab_recording_finished_c2s");

    private static final Map<UUID, CompressedServerPacketCrusher> CRUSHERS = new ConcurrentHashMap<>();

    public static void registerServer()
    {
        ServerNetwork.registerS2C(CLIENT_PLAYER_COLOR);
        ServerNetwork.registerS2C(CLIENT_CURSOR_POSITION);
        ServerNetwork.registerS2C(CLIENT_FILM_SELECTIONS);
        ServerNetwork.registerS2C(CLIENT_REPLAY_SELECTIONS);
        ServerNetwork.registerS2C(CLIENT_REPLAY_FORM_LOCK);
        ServerNetwork.registerS2C(CLIENT_REPLAY_SWAP);
        ServerNetwork.registerS2C(CLIENT_FILM_SAVED_SYNC);
        ServerNetwork.registerS2C(CLIENT_FILM_DATA_SYNC);
        ServerNetwork.registerS2C(CLIENT_UNDO_REJECTED);
        ServerNetwork.registerS2C(CLIENT_FILM_DELETED);
        ServerNetwork.registerS2C(CLIENT_FILM_RENAMED);
        ServerNetwork.registerS2C(CLIENT_FILM_LIST_CHANGED);
        ServerNetwork.registerS2C(CLIENT_FILM_JOIN_SOURCE_REQUEST);

        ServerNetwork.registerC2S(SERVER_CURSOR_POSITION);
        ServerNetwork.registerC2S(SERVER_FILM_SELECTION);
        ServerNetwork.registerC2S(SERVER_REPLAY_SELECTION);
        ServerNetwork.registerC2S(SERVER_REPLAY_FORM_LOCK);
        ServerNetwork.registerC2S(SERVER_REPLAY_SWAP);
        ServerNetwork.registerC2S(SERVER_FILM_SCREEN);
        ServerNetwork.registerC2S(SERVER_FILM_INVENTORY);
        ServerNetwork.registerC2S(SERVER_FILM_SAVE_SYNC);
        ServerNetwork.registerC2S(SERVER_FILM_DATA_SYNC);
        ServerNetwork.registerC2S(SERVER_UNDO_SYNC);
        ServerNetwork.registerC2S(SERVER_FILM_DELETED);
        ServerNetwork.registerC2S(SERVER_FILM_RENAMED);
        ServerNetwork.registerC2S(SERVER_FILM_LIST_CHANGED);
        ServerNetwork.registerC2S(SERVER_FILM_JOIN_REQUEST);
        ServerNetwork.registerC2S(SERVER_FILM_JOIN_SNAPSHOT);
        ServerNetwork.registerC2S(SERVER_FILM_LEAVE_SNAPSHOT);
        ServerNetwork.registerC2S(SERVER_FILM_STRUCTURE_SNAPSHOT);
        ServerNetwork.registerC2S(SERVER_RECORDING_BASELINE_SNAPSHOT);
        ServerNetwork.registerC2S(SERVER_RECORDING_FINISHED);

        registerPresenceReceivers();
        registerSyncReceivers();
    }

    private static void registerPresenceReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_CURSOR_POSITION),
            (payload, context) -> CollabPresenceServer.handleCursorPosition(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_SELECTION),
            (payload, context) -> CollabPresenceServer.handleFilmSelection(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_REPLAY_SELECTION),
            (payload, context) -> CollabPresenceServer.handleReplaySelection(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_REPLAY_FORM_LOCK),
            (payload, context) -> CollabPresenceServer.handleReplayFormLock(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_REPLAY_SWAP),
            (payload, context) -> CollabPresenceServer.handleReplaySwap(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_SCREEN),
            (payload, context) -> CollabPresenceServer.handleFilmScreen(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_INVENTORY),
            (payload, context) -> CollabFilmServer.handleFilmInventory(context.server(), context.player(), payload.asPacketByteBuf()));
    }

    private static void registerSyncReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_SAVE_SYNC), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";
                boolean commitOnSave = header.isReadable() && header.readBoolean();

                server.execute(() -> CollabFilmServer.handleFilmSaveSync(server, player, bytes, filmId, branch, commitOnSave));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_DATA_SYNC), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readString();
                int len = Math.max(0, Math.min(header.readInt(), 64));
                List<String> path = new ArrayList<>(len);

                for (int i = 0; i < len; i++)
                {
                    path.add(header.readString());
                }

                String branch = header.isReadable() ? header.readString(80) : "";

                server.execute(() -> CollabFilmServer.handleFilmDataSync(server, player, bytes, filmId, path, branch));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_UNDO_SYNC), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                if (bytes == null)
                {
                    return;
                }

                PacketByteBuf inner = PacketByteBufs.create();

                inner.writeBytes(bytes);
                CollabUndoServer.handleUndoSync(server, player, inner);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_DELETED), (payload, context) ->
        {
            String filmId = payload.asPacketByteBuf().readString();

            context.server().execute(() -> CollabFilmServer.markFilmDeleted(context.server(), filmId, context.player().getUuid()));
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_RENAMED), (payload, context) ->
        {
            PacketByteBuf buf = payload.asPacketByteBuf();
            String from = buf.readString();
            String to = buf.readString();

            context.server().execute(() -> CollabFilmServer.markFilmRenamed(context.server(), from, to, context.player().getUuid()));
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_LIST_CHANGED),
            (payload, context) -> context.server().execute(() -> CollabFilmServer.broadcastFilmListChanged(context.server(), context.player().getUuid())));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_JOIN_REQUEST), (payload, context) ->
        {
            String filmId = payload.asPacketByteBuf().readString();

            context.server().execute(() -> CollabFilmServer.handleJoinRequest(context.server(), context.player(), filmId));
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_JOIN_SNAPSHOT), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                UUID targetId = header.readUuid();
                String filmId = header.readString();

                server.execute(() -> CollabFilmServer.handleJoinSnapshot(server, targetId, filmId, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_LEAVE_SNAPSHOT), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";

                server.execute(() -> CollabFilmServer.handleLeaveSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_STRUCTURE_SNAPSHOT), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";

                server.execute(() -> CollabFilmServer.handleStructureSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_RECORDING_BASELINE_SNAPSHOT), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";

                server.execute(() -> CollabFilmServer.handleRecordingBaselineSnapshot(player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_RECORDING_FINISHED), (payload, context) ->
        {
            ServerPlayerEntity player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.readString(80);
                int replayIndex = header.readInt();

                server.execute(() -> CollabFilmServer.handleRecordingFinished(server, player, filmId, branch, replayIndex, bytes));
            });
        });
    }

    public static void send(ServerPlayerEntity player, Identifier channel, PacketByteBuf buf)
    {
        if (player != null)
        {
            ServerPlayNetworking.send(player, ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(channel)));
        }
    }

    public static void sendCompressed(ServerPlayerEntity player, Identifier channel, byte[] bytes, Consumer<PacketByteBuf> header)
    {
        if (player != null && bytes != null)
        {
            crusher(player).send((PlayerEntity) player, channel, bytes, header);
        }
    }

    public static void onPlayerDisconnect(MinecraftServer server, ServerPlayerEntity player)
    {
        CollabPresenceServer.onPlayerDisconnect(server, player);

        if (player != null)
        {
            CRUSHERS.remove(player.getUuid());
        }
    }

    public static void onServerStopped()
    {
        CRUSHERS.clear();
        CollabPresenceServer.reset();
        CollabFilmServer.reset();
    }

    public static CompressedServerPacketCrusher crusher(ServerPlayerEntity player)
    {
        return CRUSHERS.computeIfAbsent(player.getUuid(), (id) -> new CompressedServerPacketCrusher());
    }

    private CollabFilmNetwork()
    {}
}
