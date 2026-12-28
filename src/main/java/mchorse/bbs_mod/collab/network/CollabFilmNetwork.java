package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabUndoServer;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;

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
    public static final Identifier CLIENT_PLAYER_COLOR = new Identifier(BBSMod.MOD_ID, "collab_player_color");
    public static final Identifier CLIENT_CURSOR_POSITION = new Identifier(BBSMod.MOD_ID, "collab_cursor_position");
    public static final Identifier CLIENT_FILM_SELECTIONS = new Identifier(BBSMod.MOD_ID, "collab_film_selections");
    public static final Identifier CLIENT_REPLAY_SELECTIONS = new Identifier(BBSMod.MOD_ID, "collab_replay_selections");
    public static final Identifier CLIENT_REPLAY_FORM_LOCK = new Identifier(BBSMod.MOD_ID, "collab_replay_form_lock");
    public static final Identifier CLIENT_REPLAY_SWAP = new Identifier(BBSMod.MOD_ID, "collab_replay_swap");
    public static final Identifier CLIENT_FILM_SAVED_SYNC = new Identifier(BBSMod.MOD_ID, "collab_film_saved_sync");
    public static final Identifier CLIENT_FILM_DATA_SYNC = new Identifier(BBSMod.MOD_ID, "collab_film_data_sync");
    public static final Identifier CLIENT_UNDO_REJECTED = new Identifier(BBSMod.MOD_ID, "collab_undo_rejected");
    public static final Identifier CLIENT_FILM_DELETED = new Identifier(BBSMod.MOD_ID, "collab_film_deleted");
    public static final Identifier CLIENT_FILM_RENAMED = new Identifier(BBSMod.MOD_ID, "collab_film_renamed");
    public static final Identifier CLIENT_FILM_LIST_CHANGED = new Identifier(BBSMod.MOD_ID, "collab_film_list_changed");
    public static final Identifier CLIENT_FILM_JOIN_SOURCE_REQUEST = new Identifier(BBSMod.MOD_ID, "collab_film_join_source_request");

    public static final Identifier SERVER_CURSOR_POSITION = new Identifier(BBSMod.MOD_ID, "collab_cursor_position_c2s");
    public static final Identifier SERVER_FILM_SELECTION = new Identifier(BBSMod.MOD_ID, "collab_film_selection_c2s");
    public static final Identifier SERVER_REPLAY_SELECTION = new Identifier(BBSMod.MOD_ID, "collab_replay_selection_c2s");
    public static final Identifier SERVER_REPLAY_FORM_LOCK = new Identifier(BBSMod.MOD_ID, "collab_replay_form_lock_c2s");
    public static final Identifier SERVER_REPLAY_SWAP = new Identifier(BBSMod.MOD_ID, "collab_replay_swap_c2s");
    public static final Identifier SERVER_FILM_SCREEN = new Identifier(BBSMod.MOD_ID, "collab_film_screen_c2s");
    public static final Identifier SERVER_FILM_INVENTORY = new Identifier(BBSMod.MOD_ID, "collab_film_inventory_c2s");
    public static final Identifier SERVER_FILM_SAVE_SYNC = new Identifier(BBSMod.MOD_ID, "collab_film_save_sync_c2s");
    public static final Identifier SERVER_FILM_DATA_SYNC = new Identifier(BBSMod.MOD_ID, "collab_film_data_sync_c2s");
    public static final Identifier SERVER_UNDO_SYNC = new Identifier(BBSMod.MOD_ID, "collab_undo_sync_c2s");
    public static final Identifier SERVER_FILM_JOIN_REQUEST = new Identifier(BBSMod.MOD_ID, "collab_film_join_request_c2s");
    public static final Identifier SERVER_FILM_JOIN_SNAPSHOT = new Identifier(BBSMod.MOD_ID, "collab_film_join_snapshot_c2s");
    public static final Identifier SERVER_FILM_LEAVE_SNAPSHOT = new Identifier(BBSMod.MOD_ID, "collab_film_leave_snapshot_c2s");
    public static final Identifier SERVER_FILM_STRUCTURE_SNAPSHOT = new Identifier(BBSMod.MOD_ID, "collab_film_structure_snapshot_c2s");
    public static final Identifier SERVER_RECORDING_BASELINE_SNAPSHOT = new Identifier(BBSMod.MOD_ID, "collab_recording_baseline_c2s");
    public static final Identifier SERVER_RECORDING_FINISHED = new Identifier(BBSMod.MOD_ID, "collab_recording_finished_c2s");

    private static final Map<UUID, CompressedServerPacketCrusher> CRUSHERS = new ConcurrentHashMap<>();

    public static void registerServer()
    {


        registerPresenceReceivers();
        registerSyncReceivers();
    }

    private static void registerPresenceReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(SERVER_CURSOR_POSITION,
            (server, player, handler, buf, responder) -> CollabPresenceServer.handleCursorPosition(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_SELECTION,
            (server, player, handler, buf, responder) -> CollabPresenceServer.handleFilmSelection(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_REPLAY_SELECTION,
            (server, player, handler, buf, responder) -> CollabPresenceServer.handleReplaySelection(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_REPLAY_FORM_LOCK,
            (server, player, handler, buf, responder) -> CollabPresenceServer.handleReplayFormLock(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_REPLAY_SWAP,
            (server, player, handler, buf, responder) -> CollabPresenceServer.handleReplaySwap(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_SCREEN,
            (server, player, handler, buf, responder) -> CollabPresenceServer.handleFilmScreen(server, player, buf));
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_INVENTORY,
            (server, player, handler, buf, responder) -> CollabFilmServer.handleFilmInventory(server, player, buf));
    }

    private static void registerSyncReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_SAVE_SYNC, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";
                boolean commitOnSave = header.isReadable() && header.readBoolean();

                server.execute(() -> CollabFilmServer.handleFilmSaveSync(server, player, bytes, filmId, branch, commitOnSave));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_DATA_SYNC, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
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
        ServerPlayNetworking.registerGlobalReceiver(SERVER_UNDO_SYNC, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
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
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_JOIN_REQUEST, (server, player, handler, buf, responder) ->
        {
            String filmId = buf.readString();

            server.execute(() -> CollabFilmServer.handleJoinRequest(server, player, filmId));
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_JOIN_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                UUID targetId = header.readUuid();
                String filmId = header.readString();

                server.execute(() -> CollabFilmServer.handleJoinSnapshot(server, player, targetId, filmId, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_LEAVE_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";

                server.execute(() -> CollabFilmServer.handleLeaveSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_STRUCTURE_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";

                server.execute(() -> CollabFilmServer.handleStructureSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_RECORDING_BASELINE_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readString();
                String branch = header.isReadable() ? header.readString(80) : "";

                server.execute(() -> CollabFilmServer.handleRecordingBaselineSnapshot(player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_RECORDING_FINISHED, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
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
            ServerPlayNetworking.send(player, channel, buf);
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
            CollabFilmServer.onPlayerDisconnect(player.getUuid());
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
