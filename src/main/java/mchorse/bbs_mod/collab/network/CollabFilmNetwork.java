package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabUndoServer;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.ServerPackets;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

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
    public static final ResourceLocation CLIENT_PLAYER_COLOR = Ids.of(BBSMod.MOD_ID, "collab_player_color");
    public static final ResourceLocation CLIENT_CURSOR_POSITION = Ids.of(BBSMod.MOD_ID, "collab_cursor_position");
    public static final ResourceLocation CLIENT_FILM_SELECTIONS = Ids.of(BBSMod.MOD_ID, "collab_film_selections");
    public static final ResourceLocation CLIENT_REPLAY_SELECTIONS = Ids.of(BBSMod.MOD_ID, "collab_replay_selections");
    public static final ResourceLocation CLIENT_REPLAY_FORM_LOCK = Ids.of(BBSMod.MOD_ID, "collab_replay_form_lock");
    public static final ResourceLocation CLIENT_REPLAY_SWAP = Ids.of(BBSMod.MOD_ID, "collab_replay_swap");
    public static final ResourceLocation CLIENT_FILM_SAVED_SYNC = Ids.of(BBSMod.MOD_ID, "collab_film_saved_sync");
    public static final ResourceLocation CLIENT_FILM_DATA_SYNC = Ids.of(BBSMod.MOD_ID, "collab_film_data_sync");
    public static final ResourceLocation CLIENT_UNDO_REJECTED = Ids.of(BBSMod.MOD_ID, "collab_undo_rejected");
    public static final ResourceLocation CLIENT_FILM_DELETED = Ids.of(BBSMod.MOD_ID, "collab_film_deleted");
    public static final ResourceLocation CLIENT_FILM_RENAMED = Ids.of(BBSMod.MOD_ID, "collab_film_renamed");
    public static final ResourceLocation CLIENT_FILM_LIST_CHANGED = Ids.of(BBSMod.MOD_ID, "collab_film_list_changed");
    public static final ResourceLocation CLIENT_FILM_JOIN_SOURCE_REQUEST = Ids.of(BBSMod.MOD_ID, "collab_film_join_source_request");

    public static final ResourceLocation SERVER_CURSOR_POSITION = Ids.of(BBSMod.MOD_ID, "collab_cursor_position_c2s");
    public static final ResourceLocation SERVER_FILM_SELECTION = Ids.of(BBSMod.MOD_ID, "collab_film_selection_c2s");
    public static final ResourceLocation SERVER_REPLAY_SELECTION = Ids.of(BBSMod.MOD_ID, "collab_replay_selection_c2s");
    public static final ResourceLocation SERVER_REPLAY_FORM_LOCK = Ids.of(BBSMod.MOD_ID, "collab_replay_form_lock_c2s");
    public static final ResourceLocation SERVER_REPLAY_SWAP = Ids.of(BBSMod.MOD_ID, "collab_replay_swap_c2s");
    public static final ResourceLocation SERVER_FILM_SCREEN = Ids.of(BBSMod.MOD_ID, "collab_film_screen_c2s");
    public static final ResourceLocation SERVER_FILM_INVENTORY = Ids.of(BBSMod.MOD_ID, "collab_film_inventory_c2s");
    public static final ResourceLocation SERVER_FILM_SAVE_SYNC = Ids.of(BBSMod.MOD_ID, "collab_film_save_sync_c2s");
    public static final ResourceLocation SERVER_FILM_DATA_SYNC = Ids.of(BBSMod.MOD_ID, "collab_film_data_sync_c2s");
    public static final ResourceLocation SERVER_UNDO_SYNC = Ids.of(BBSMod.MOD_ID, "collab_undo_sync_c2s");
    public static final ResourceLocation SERVER_FILM_JOIN_REQUEST = Ids.of(BBSMod.MOD_ID, "collab_film_join_request_c2s");
    public static final ResourceLocation SERVER_FILM_JOIN_SNAPSHOT = Ids.of(BBSMod.MOD_ID, "collab_film_join_snapshot_c2s");
    public static final ResourceLocation SERVER_FILM_LEAVE_SNAPSHOT = Ids.of(BBSMod.MOD_ID, "collab_film_leave_snapshot_c2s");
    public static final ResourceLocation SERVER_FILM_STRUCTURE_SNAPSHOT = Ids.of(BBSMod.MOD_ID, "collab_film_structure_snapshot_c2s");
    public static final ResourceLocation SERVER_RECORDING_BASELINE_SNAPSHOT = Ids.of(BBSMod.MOD_ID, "collab_recording_baseline_c2s");
    public static final ResourceLocation SERVER_RECORDING_FINISHED = Ids.of(BBSMod.MOD_ID, "collab_recording_finished_c2s");

    private static final Map<UUID, CompressedServerPacketCrusher> CRUSHERS = new ConcurrentHashMap<>();

    public static void registerServer()
    {
        ServerPackets.registerS2C(CLIENT_PLAYER_COLOR);
        ServerPackets.registerS2C(CLIENT_CURSOR_POSITION);
        ServerPackets.registerS2C(CLIENT_FILM_SELECTIONS);
        ServerPackets.registerS2C(CLIENT_REPLAY_SELECTIONS);
        ServerPackets.registerS2C(CLIENT_REPLAY_FORM_LOCK);
        ServerPackets.registerS2C(CLIENT_REPLAY_SWAP);
        ServerPackets.registerS2C(CLIENT_FILM_SAVED_SYNC);
        ServerPackets.registerS2C(CLIENT_FILM_DATA_SYNC);
        ServerPackets.registerS2C(CLIENT_UNDO_REJECTED);
        ServerPackets.registerS2C(CLIENT_FILM_DELETED);
        ServerPackets.registerS2C(CLIENT_FILM_RENAMED);
        ServerPackets.registerS2C(CLIENT_FILM_LIST_CHANGED);
        ServerPackets.registerS2C(CLIENT_FILM_JOIN_SOURCE_REQUEST);

        ServerPackets.registerC2S(SERVER_CURSOR_POSITION);
        ServerPackets.registerC2S(SERVER_FILM_SELECTION);
        ServerPackets.registerC2S(SERVER_REPLAY_SELECTION);
        ServerPackets.registerC2S(SERVER_REPLAY_FORM_LOCK);
        ServerPackets.registerC2S(SERVER_REPLAY_SWAP);
        ServerPackets.registerC2S(SERVER_FILM_SCREEN);
        ServerPackets.registerC2S(SERVER_FILM_INVENTORY);
        ServerPackets.registerC2S(SERVER_FILM_SAVE_SYNC);
        ServerPackets.registerC2S(SERVER_FILM_DATA_SYNC);
        ServerPackets.registerC2S(SERVER_UNDO_SYNC);
        ServerPackets.registerC2S(SERVER_FILM_JOIN_REQUEST);
        ServerPackets.registerC2S(SERVER_FILM_JOIN_SNAPSHOT);
        ServerPackets.registerC2S(SERVER_FILM_LEAVE_SNAPSHOT);
        ServerPackets.registerC2S(SERVER_FILM_STRUCTURE_SNAPSHOT);
        ServerPackets.registerC2S(SERVER_RECORDING_BASELINE_SNAPSHOT);
        ServerPackets.registerC2S(SERVER_RECORDING_FINISHED);

        registerPresenceReceivers();
        registerSyncReceivers();
    }

    private static void registerPresenceReceivers()
    {
        ServerPackets.receive(SERVER_CURSOR_POSITION,
            (server, player, buf) -> CollabPresenceServer.handleCursorPosition(server, player, buf));
        ServerPackets.receive(SERVER_FILM_SELECTION,
            (server, player, buf) -> CollabPresenceServer.handleFilmSelection(server, player, buf));
        ServerPackets.receive(SERVER_REPLAY_SELECTION,
            (server, player, buf) -> CollabPresenceServer.handleReplaySelection(server, player, buf));
        ServerPackets.receive(SERVER_REPLAY_FORM_LOCK,
            (server, player, buf) -> CollabPresenceServer.handleReplayFormLock(server, player, buf));
        ServerPackets.receive(SERVER_REPLAY_SWAP,
            (server, player, buf) -> CollabPresenceServer.handleReplaySwap(server, player, buf));
        ServerPackets.receive(SERVER_FILM_SCREEN,
            (server, player, buf) -> CollabPresenceServer.handleFilmScreen(server, player, buf));
        ServerPackets.receive(SERVER_FILM_INVENTORY,
            (server, player, buf) -> CollabFilmServer.handleFilmInventory(server, player, buf));
    }

    private static void registerSyncReceivers()
    {
        ServerPackets.receive(SERVER_FILM_SAVE_SYNC, (server, player, buf) ->
        {
            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";
                boolean commitOnSave = header.isReadable() && header.readBoolean();

                server.execute(() -> CollabFilmServer.handleFilmSaveSync(server, player, bytes, filmId, branch, commitOnSave));
            });
        });
        ServerPackets.receive(SERVER_FILM_DATA_SYNC, (server, player, buf) ->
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
        ServerPackets.receive(SERVER_UNDO_SYNC, (server, player, buf) ->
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
        ServerPackets.receive(SERVER_FILM_JOIN_REQUEST, (server, player, buf) ->
        {
            String filmId = buf.readUtf();

            server.execute(() -> CollabFilmServer.handleJoinRequest(server, player, filmId));
        });
        ServerPackets.receive(SERVER_FILM_JOIN_SNAPSHOT, (server, player, buf) ->
        {
            crusher(player).receive(buf, (bytes, header) ->
            {
                UUID targetId = header.readUUID();
                String filmId = header.readUtf();

                server.execute(() -> CollabFilmServer.handleJoinSnapshot(server, player, targetId, filmId, bytes));
            });
        });
        ServerPackets.receive(SERVER_FILM_LEAVE_SNAPSHOT, (server, player, buf) ->
        {
            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleLeaveSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPackets.receive(SERVER_FILM_STRUCTURE_SNAPSHOT, (server, player, buf) ->
        {
            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleStructureSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPackets.receive(SERVER_RECORDING_BASELINE_SNAPSHOT, (server, player, buf) ->
        {
            crusher(player).receive(buf, (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleRecordingBaselineSnapshot(player, filmId, branch, bytes));
            });
        });
        ServerPackets.receive(SERVER_RECORDING_FINISHED, (server, player, buf) ->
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
            ServerPackets.send(player, channel, buf);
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
