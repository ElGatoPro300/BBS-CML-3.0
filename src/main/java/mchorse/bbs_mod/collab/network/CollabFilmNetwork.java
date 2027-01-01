package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabUndoServer;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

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
    public static final ResourceLocation CLIENT_PLAYER_COLOR = new ResourceLocation(BBSMod.MOD_ID, "collab_player_color");
    public static final ResourceLocation CLIENT_CURSOR_POSITION = new ResourceLocation(BBSMod.MOD_ID, "collab_cursor_position");
    public static final ResourceLocation CLIENT_FILM_SELECTIONS = new ResourceLocation(BBSMod.MOD_ID, "collab_film_selections");
    public static final ResourceLocation CLIENT_REPLAY_SELECTIONS = new ResourceLocation(BBSMod.MOD_ID, "collab_replay_selections");
    public static final ResourceLocation CLIENT_REPLAY_FORM_LOCK = new ResourceLocation(BBSMod.MOD_ID, "collab_replay_form_lock");
    public static final ResourceLocation CLIENT_REPLAY_SWAP = new ResourceLocation(BBSMod.MOD_ID, "collab_replay_swap");
    public static final ResourceLocation CLIENT_FILM_SAVED_SYNC = new ResourceLocation(BBSMod.MOD_ID, "collab_film_saved_sync");
    public static final ResourceLocation CLIENT_FILM_DATA_SYNC = new ResourceLocation(BBSMod.MOD_ID, "collab_film_data_sync");
    public static final ResourceLocation CLIENT_UNDO_REJECTED = new ResourceLocation(BBSMod.MOD_ID, "collab_undo_rejected");
    public static final ResourceLocation CLIENT_FILM_DELETED = new ResourceLocation(BBSMod.MOD_ID, "collab_film_deleted");
    public static final ResourceLocation CLIENT_FILM_RENAMED = new ResourceLocation(BBSMod.MOD_ID, "collab_film_renamed");
    public static final ResourceLocation CLIENT_FILM_LIST_CHANGED = new ResourceLocation(BBSMod.MOD_ID, "collab_film_list_changed");
    public static final ResourceLocation CLIENT_FILM_JOIN_SOURCE_REQUEST = new ResourceLocation(BBSMod.MOD_ID, "collab_film_join_source_request");

    public static final ResourceLocation SERVER_CURSOR_POSITION = new ResourceLocation(BBSMod.MOD_ID, "collab_cursor_position_c2s");
    public static final ResourceLocation SERVER_FILM_SELECTION = new ResourceLocation(BBSMod.MOD_ID, "collab_film_selection_c2s");
    public static final ResourceLocation SERVER_REPLAY_SELECTION = new ResourceLocation(BBSMod.MOD_ID, "collab_replay_selection_c2s");
    public static final ResourceLocation SERVER_REPLAY_FORM_LOCK = new ResourceLocation(BBSMod.MOD_ID, "collab_replay_form_lock_c2s");
    public static final ResourceLocation SERVER_REPLAY_SWAP = new ResourceLocation(BBSMod.MOD_ID, "collab_replay_swap_c2s");
    public static final ResourceLocation SERVER_FILM_SCREEN = new ResourceLocation(BBSMod.MOD_ID, "collab_film_screen_c2s");
    public static final ResourceLocation SERVER_FILM_INVENTORY = new ResourceLocation(BBSMod.MOD_ID, "collab_film_inventory_c2s");
    public static final ResourceLocation SERVER_FILM_SAVE_SYNC = new ResourceLocation(BBSMod.MOD_ID, "collab_film_save_sync_c2s");
    public static final ResourceLocation SERVER_FILM_DATA_SYNC = new ResourceLocation(BBSMod.MOD_ID, "collab_film_data_sync_c2s");
    public static final ResourceLocation SERVER_UNDO_SYNC = new ResourceLocation(BBSMod.MOD_ID, "collab_undo_sync_c2s");
    public static final ResourceLocation SERVER_FILM_JOIN_REQUEST = new ResourceLocation(BBSMod.MOD_ID, "collab_film_join_request_c2s");
    public static final ResourceLocation SERVER_FILM_JOIN_SNAPSHOT = new ResourceLocation(BBSMod.MOD_ID, "collab_film_join_snapshot_c2s");
    public static final ResourceLocation SERVER_FILM_LEAVE_SNAPSHOT = new ResourceLocation(BBSMod.MOD_ID, "collab_film_leave_snapshot_c2s");
    public static final ResourceLocation SERVER_FILM_STRUCTURE_SNAPSHOT = new ResourceLocation(BBSMod.MOD_ID, "collab_film_structure_snapshot_c2s");
    public static final ResourceLocation SERVER_RECORDING_BASELINE_SNAPSHOT = new ResourceLocation(BBSMod.MOD_ID, "collab_recording_baseline_c2s");
    public static final ResourceLocation SERVER_RECORDING_FINISHED = new ResourceLocation(BBSMod.MOD_ID, "collab_recording_finished_c2s");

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
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";
                boolean commitOnSave = header.isReadable() && header.readBoolean();

                server.execute(() -> CollabFilmServer.handleFilmSaveSync(server, player, bytes, filmId, branch, commitOnSave));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_DATA_SYNC, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                int len = Math.max(0, Math.min(header.readInt(), 64));
                List<String> path = new ArrayList<>(len);

                for (int i = 0; i < len; i++)
                {
                    path.add(header.readUtf());
                }

                String branch = header.isReadable() ? header.readUtf(80) : "";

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

                FriendlyByteBuf inner = PacketByteBufs.create();

                inner.writeBytes(bytes);
                CollabUndoServer.handleUndoSync(server, player, inner);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_JOIN_REQUEST, (server, player, handler, buf, responder) ->
        {
            String filmId = buf.readUtf();

            server.execute(() -> CollabFilmServer.handleJoinRequest(server, player, filmId));
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_JOIN_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                UUID targetId = header.readUUID();
                String filmId = header.readUtf();

                server.execute(() -> CollabFilmServer.handleJoinSnapshot(server, player, targetId, filmId, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_LEAVE_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleLeaveSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_FILM_STRUCTURE_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleStructureSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_RECORDING_BASELINE_SNAPSHOT, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleRecordingBaselineSnapshot(player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SERVER_RECORDING_FINISHED, (server, player, handler, buf, responder) ->
        {

            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.readUtf(80);
                int replayIndex = header.readInt();

                server.execute(() -> CollabFilmServer.handleRecordingFinished(server, player, filmId, branch, replayIndex, bytes));
            });
        });
    }

    public static void send(ServerPlayer player, ResourceLocation channel, FriendlyByteBuf buf)
    {
        if (player != null)
        {
            ServerPlayNetworking.send(player, channel, buf);
        }
    }

    public static void sendCompressed(ServerPlayer player, ResourceLocation channel, byte[] bytes, Consumer<FriendlyByteBuf> header)
    {
        if (player != null && bytes != null)
        {
            crusher(player).send((Player) player, channel, bytes, header);
        }
    }

    public static void onPlayerDisconnect(MinecraftServer server, ServerPlayer player)
    {
        CollabPresenceServer.onPlayerDisconnect(server, player);

        if (player != null)
        {
            CollabFilmServer.onPlayerDisconnect(player.getUUID());
            CRUSHERS.remove(player.getUUID());
        }
    }

    public static void onServerStopped()
    {
        CRUSHERS.clear();
        CollabPresenceServer.reset();
        CollabFilmServer.reset();
    }

    public static CompressedServerPacketCrusher crusher(ServerPlayer player)
    {
        return CRUSHERS.computeIfAbsent(player.getUUID(), (id) -> new CompressedServerPacketCrusher());
    }

    private CollabFilmNetwork()
    {}
}
