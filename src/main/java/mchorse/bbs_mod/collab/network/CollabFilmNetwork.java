package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabUndoServer;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;
import mchorse.bbs_mod.network.ServerNetwork;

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
    public static final ResourceLocation CLIENT_PLAYER_COLOR = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_player_color");
    public static final ResourceLocation CLIENT_CURSOR_POSITION = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_cursor_position");
    public static final ResourceLocation CLIENT_FILM_SELECTIONS = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_selections");
    public static final ResourceLocation CLIENT_REPLAY_SELECTIONS = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_replay_selections");
    public static final ResourceLocation CLIENT_REPLAY_FORM_LOCK = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_replay_form_lock");
    public static final ResourceLocation CLIENT_REPLAY_SWAP = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_replay_swap");
    public static final ResourceLocation CLIENT_FILM_SAVED_SYNC = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_saved_sync");
    public static final ResourceLocation CLIENT_FILM_DATA_SYNC = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_data_sync");
    public static final ResourceLocation CLIENT_UNDO_REJECTED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_undo_rejected");
    public static final ResourceLocation CLIENT_FILM_DELETED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_deleted");
    public static final ResourceLocation CLIENT_FILM_RENAMED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_renamed");
    public static final ResourceLocation CLIENT_FILM_LIST_CHANGED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_list_changed");
    public static final ResourceLocation CLIENT_FILM_JOIN_SOURCE_REQUEST = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_join_source_request");

    public static final ResourceLocation SERVER_CURSOR_POSITION = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_cursor_position_c2s");
    public static final ResourceLocation SERVER_FILM_SELECTION = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_selection_c2s");
    public static final ResourceLocation SERVER_REPLAY_SELECTION = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_replay_selection_c2s");
    public static final ResourceLocation SERVER_REPLAY_FORM_LOCK = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_replay_form_lock_c2s");
    public static final ResourceLocation SERVER_REPLAY_SWAP = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_replay_swap_c2s");
    public static final ResourceLocation SERVER_FILM_SCREEN = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_screen_c2s");
    public static final ResourceLocation SERVER_FILM_INVENTORY = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_inventory_c2s");
    public static final ResourceLocation SERVER_FILM_SAVE_SYNC = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_save_sync_c2s");
    public static final ResourceLocation SERVER_FILM_DATA_SYNC = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_data_sync_c2s");
    public static final ResourceLocation SERVER_UNDO_SYNC = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_undo_sync_c2s");
    public static final ResourceLocation SERVER_FILM_JOIN_REQUEST = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_join_request_c2s");
    public static final ResourceLocation SERVER_FILM_JOIN_SNAPSHOT = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_join_snapshot_c2s");
    public static final ResourceLocation SERVER_FILM_LEAVE_SNAPSHOT = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_leave_snapshot_c2s");
    public static final ResourceLocation SERVER_FILM_STRUCTURE_SNAPSHOT = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_structure_snapshot_c2s");
    public static final ResourceLocation SERVER_RECORDING_BASELINE_SNAPSHOT = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_recording_baseline_c2s");
    public static final ResourceLocation SERVER_RECORDING_FINISHED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_recording_finished_c2s");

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
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";
                boolean commitOnSave = header.isReadable() && header.readBoolean();

                server.execute(() -> CollabFilmServer.handleFilmSaveSync(server, player, bytes, filmId, branch, commitOnSave));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_DATA_SYNC), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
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
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_UNDO_SYNC), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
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
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_JOIN_REQUEST), (payload, context) ->
        {
            String filmId = payload.asPacketByteBuf().readUtf();

            context.server().execute(() -> CollabFilmServer.handleJoinRequest(context.server(), context.player(), filmId));
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_JOIN_SNAPSHOT), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                UUID targetId = header.readUUID();
                String filmId = header.readUtf();

                server.execute(() -> CollabFilmServer.handleJoinSnapshot(server, player, targetId, filmId, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_LEAVE_SNAPSHOT), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleLeaveSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_FILM_STRUCTURE_SNAPSHOT), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleStructureSnapshot(server, player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_RECORDING_BASELINE_SNAPSHOT), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
            {
                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";

                server.execute(() -> CollabFilmServer.handleRecordingBaselineSnapshot(player, filmId, branch, bytes));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(SERVER_RECORDING_FINISHED), (payload, context) ->
        {
            ServerPlayer player = context.player();
            MinecraftServer server = context.server();

            crusher(player).receive(payload.asPacketByteBuf(), (bytes, header) ->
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
            ServerPlayNetworking.send(player, ServerNetwork.BufPayload.from(buf, ServerNetwork.idFor(channel)));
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
