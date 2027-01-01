package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.film.CollabFilmSnapshotClient;
import mchorse.bbs_mod.collab.film.CollabFilmSyncClient;
import mchorse.bbs_mod.collab.film.CollabPovMerge;
import mchorse.bbs_mod.collab.film.CollabRecordingSync;
import mchorse.bbs_mod.collab.film.CollabUndoGuard;
import mchorse.bbs_mod.collab.film.CollabUndoSync;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.collab.presence.CollabPresenceTypes;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.platform.ClientPackets;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.DataPath;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side network registry and packet IO for live presence, incremental/full film sync,
 * optimistic undo/redo, active-editor snapshots, and recording merges.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabFilmClientNetwork
{
    private static final CompressedClientPacketCrusher CRUSHER = new CompressedClientPacketCrusher();

    public static boolean isConnected()
    {
        return ClientNetwork.isIsBBSModOnServer() && Minecraft.getInstance().player != null;
    }

    public static void registerClient()
    {
        CollabUndoGuard.registerPreApplyHook();

        ClientPackets.receive(CollabFilmNetwork.CLIENT_PLAYER_COLOR, (client, buf) ->
        {
            UUID playerId = buf.readUUID();
            int color = buf.readInt();

            client.execute(() -> CollabPresenceClient.setPlayerColor(playerId, color));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_CURSOR_POSITION, (client, buf) ->
        {
            boolean full = buf.readBoolean();
            int count = Math.max(0, Math.min(buf.readInt(), 256));
            Map<UUID, CollabPresenceTypes.CursorPosition> incoming = new HashMap<>(count);

            for (int i = 0; i < count; i++)
            {
                UUID uuid = buf.readUUID();
                int editorType = buf.readInt();
                float tick = buf.readFloat();
                float row = buf.readFloat();
                int selCount = Math.max(0, Math.min(buf.readInt(), 512));
                List<Integer> selected = new ArrayList<>(selCount);

                for (int s = 0; s < selCount; s++)
                {
                    selected.add(buf.readInt());
                }

                int playheadTick = buf.isReadable(4) ? buf.readInt() : -1;

                incoming.put(uuid, new CollabPresenceTypes.CursorPosition(editorType, tick, row, selected, playheadTick));
            }

            client.execute(() -> CollabPresenceClient.applyCursorPacket(full, incoming));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_FILM_SELECTIONS, (client, buf) ->
        {
            int count = Math.max(0, Math.min(buf.readInt(), 256));
            Map<UUID, String> selections = new HashMap<>(count);

            for (int i = 0; i < count; i++)
            {
                selections.put(buf.readUUID(), buf.readUtf());
            }

            client.execute(() -> CollabPresenceClient.replaceFilmSelections(selections));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_REPLAY_SELECTIONS, (client, buf) ->
        {
            int count = Math.max(0, Math.min(buf.readInt(), 256));
            Map<UUID, Integer> selections = new HashMap<>(count);

            for (int i = 0; i < count; i++)
            {
                selections.put(buf.readUUID(), buf.readInt());
            }

            client.execute(() -> CollabPresenceClient.replaceReplaySelections(selections));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_REPLAY_FORM_LOCK, (client, buf) ->
        {
            int count = Math.max(0, Math.min(buf.readInt(), 256));
            Map<UUID, String> locks = new HashMap<>(count);

            for (int i = 0; i < count; i++)
            {
                locks.put(buf.readUUID(), buf.readUtf());
            }

            client.execute(() -> CollabPresenceClient.replaceReplayFormLocks(locks));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_REPLAY_SWAP, (client, buf) ->
        {
            String filmId = buf.readUtf();
            int from = buf.readInt();
            int to = buf.readInt();

            client.execute(() -> CollabFilmSyncClient.applyReplaySwap(filmId, from, to));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_FILM_SAVED_SYNC, (client, buf) ->
            CRUSHER.receive(buf, (bytes, header) ->
            {
                if (bytes == null)
                {
                    return;
                }

                String filmId = header.readUtf();
                String branch = header.isReadable() ? header.readUtf(80) : "";
                BaseType data = DataStorageUtils.readFromBytes(bytes);

                if (data != null && data.isMap())
                {
                    client.execute(() -> CollabFilmSyncClient.handleFilmSavedSync(filmId, branch, data));
                }
            })
        );

        ClientPackets.receive(CollabFilmNetwork.CLIENT_FILM_DATA_SYNC, (client, buf) ->
            CRUSHER.receive(buf, (bytes, header) ->
            {
                if (bytes == null)
                {
                    return;
                }

                String filmId = header.readUtf();
                String branch = header.readUtf(80);
                int pathLen = Math.max(0, Math.min(header.readInt(), 64));
                List<String> path = new ArrayList<>(pathLen);

                for (int i = 0; i < pathLen; i++)
                {
                    path.add(header.readUtf());
                }

                BaseType data = DataStorageUtils.readFromBytes(bytes);

                if (data != null)
                {
                    client.execute(() -> CollabFilmSyncClient.handleFilmDataSync(filmId, branch, path, data));
                }
            })
        );

        ClientPackets.receive(CollabFilmNetwork.CLIENT_UNDO_REJECTED, (client, buf) ->
            CRUSHER.receive(buf, (bytes, header) -> CollabFilmSyncClient.handleUndoRejected(bytes))
        );

        ClientPackets.receive(CollabFilmNetwork.CLIENT_FILM_DELETED, (client, buf) ->
        {
            String filmId = buf.readUtf();

            client.execute(() -> CollabFilmSyncClient.handleFilmDeleted(filmId));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_FILM_RENAMED, (client, buf) ->
        {
            String oldId = buf.readUtf();
            String newId = buf.readUtf();

            client.execute(() -> CollabFilmSyncClient.handleFilmRenamed(oldId, newId));
        });

        ClientPackets.receive(CollabFilmNetwork.CLIENT_FILM_LIST_CHANGED, (client, buf) ->
            client.execute(CollabFilmSyncClient::handleFilmListChanged)
        );

        ClientPackets.receive(CollabFilmNetwork.CLIENT_FILM_JOIN_SOURCE_REQUEST, (client, buf) ->
        {
            UUID requesterId = buf.readUUID();
            String filmId = buf.readUtf();

            client.execute(() -> CollabFilmSnapshotClient.handleJoinSourceRequest(requesterId, filmId));
        });
    }

    public static void sendCursorPosition(String filmId, int editorType, float tick, float row, List<Integer> selectedIndices, int playheadTick)
    {
        if (!isConnected())
        {
            return;
        }

        List<Integer> list = selectedIndices == null ? List.of() : selectedIndices;
        int selCount = Math.min(list.size(), 512);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId == null ? "" : filmId);
        buf.writeInt(editorType);
        buf.writeFloat(tick);
        buf.writeFloat(row);
        buf.writeInt(selCount);

        for (int i = 0; i < selCount; i++)
        {
            buf.writeInt(list.get(i));
        }

        buf.writeInt(playheadTick);
        send(CollabFilmNetwork.SERVER_CURSOR_POSITION, buf);
    }

    public static void sendFilmSelection(String filmId)
    {
        CollabPresenceClient.setLocalFilmSelection(filmId);

        if (!isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId == null ? "" : filmId);
        send(CollabFilmNetwork.SERVER_FILM_SELECTION, buf);
    }

    public static void sendReplaySelection(String filmId, int replayIndex)
    {
        CollabPresenceClient.setLocalReplaySelection(filmId, replayIndex);

        if (!isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId == null ? "" : filmId);
        buf.writeInt(replayIndex);
        send(CollabFilmNetwork.SERVER_REPLAY_SELECTION, buf);
    }

    public static void sendReplayFormLock(String filmId, int replayIndex)
    {
        if (!isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId == null ? "" : filmId);
        buf.writeInt(replayIndex);
        send(CollabFilmNetwork.SERVER_REPLAY_FORM_LOCK, buf);
    }

    public static void sendReplaySwap(String filmId, int from, int to)
    {
        if (!isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId == null ? "" : filmId);
        buf.writeInt(from);
        buf.writeInt(to);
        send(CollabFilmNetwork.SERVER_REPLAY_SWAP, buf);
    }

    public static void sendFilmScreen(String filmId)
    {
        if (!isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId == null ? "" : filmId);
        send(CollabFilmNetwork.SERVER_FILM_SCREEN, buf);
    }

    public static void sendCaptureInventory(String filmId)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        send(CollabFilmNetwork.SERVER_FILM_INVENTORY, buf);
    }

    public static void sendFilmSaveSync(String filmId, Film film)
    {
        sendFilmSaveSync(filmId, film, false);
    }

    public static void sendFilmSaveSync(String filmId, Film film, boolean commitOnSave)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || film == null)
        {
            return;
        }

        Player player = Minecraft.getInstance().player;

        MapType payload = film.toData().asMap();
        payload.put(CollabPovMerge.BASE_KEY, CollabPovMerge.filmBaseline(CollabFilmCache.getCachedFilmData(filmId)));

        CRUSHER.send(player, CollabFilmNetwork.SERVER_FILM_SAVE_SYNC, payload, (buf) ->
        {
            buf.writeUtf(filmId);
            buf.writeUtf(CollabFilmCache.getFilmBranch(filmId));
            buf.writeBoolean(commitOnSave);
        });
    }

    public static void sendFilmDataSync(String filmId, BaseValue value)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || value == null)
        {
            return;
        }

        DataPath path = value.getPath();

        sendFilmDataPayload(filmId, path.strings, value.toData());
    }

    public static void sendFilmDataSyncWithPath(String filmId, List<String> path, BaseValue value)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || value == null || path == null)
        {
            return;
        }

        sendFilmDataPayload(filmId, path, value.toData());
    }

    public static void sendFilmDataPayload(String filmId, List<String> path, BaseType payload)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || path == null || payload == null)
        {
            return;
        }

        Player player = Minecraft.getInstance().player;

        CRUSHER.send(player, CollabFilmNetwork.SERVER_FILM_DATA_SYNC, payload, (buf) ->
        {
            buf.writeUtf(filmId);
            buf.writeInt(path.size());

            for (String seg : path)
            {
                buf.writeUtf(seg);
            }

            buf.writeUtf(CollabFilmCache.getFilmBranch(filmId));
        });
    }

    public static void sendUndoSync(String filmId, List<CollabUndoSync.UndoChangePayload> changes)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || changes == null || changes.isEmpty())
        {
            return;
        }

        FriendlyByteBuf body = new FriendlyByteBuf(Unpooled.buffer());

        body.writeUtf(filmId);
        body.writeUtf(CollabFilmCache.getFilmBranch(filmId));
        body.writeInt(changes.size());

        for (CollabUndoSync.UndoChangePayload change : changes)
        {
            body.writeInt(change.path.size());

            for (String seg : change.path)
            {
                body.writeUtf(seg);
            }

            byte[] post = DataStorageUtils.writeToBytes(change.data);
            byte[] pre = DataStorageUtils.writeToBytes(change.expected);

            body.writeInt(post.length);
            body.writeBytes(post);
            body.writeInt(pre.length);
            body.writeBytes(pre);
        }

        byte[] payload = new byte[body.readableBytes()];

        body.readBytes(payload);
        CRUSHER.send((Player) Minecraft.getInstance().player, CollabFilmNetwork.SERVER_UNDO_SYNC, payload, null);
    }

    public static void sendFilmJoinRequest(String filmId)
    {
        if (!isConnected())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId == null ? "" : filmId);
        send(CollabFilmNetwork.SERVER_FILM_JOIN_REQUEST, buf);
    }

    public static void sendFilmJoinSnapshot(UUID targetId, String filmId, Film film)
    {
        if (!isConnected() || targetId == null || filmId == null || film == null)
        {
            return;
        }

        CRUSHER.send((Player) Minecraft.getInstance().player, CollabFilmNetwork.SERVER_FILM_JOIN_SNAPSHOT, film.toData(), (buf) ->
        {
            buf.writeUUID(targetId);
            buf.writeUtf(filmId);
        });
    }

    public static void sendFilmLeaveSnapshot(String filmId, Film film)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || film == null)
        {
            return;
        }

        CRUSHER.send((Player) Minecraft.getInstance().player, CollabFilmNetwork.SERVER_FILM_LEAVE_SNAPSHOT, film.toData(), (buf) ->
        {
            buf.writeUtf(filmId);
            buf.writeUtf(CollabFilmCache.getFilmBranch(filmId));
        });
    }

    public static void sendFilmStructureSnapshot(String filmId, Film film)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || film == null)
        {
            return;
        }

        CRUSHER.send((Player) Minecraft.getInstance().player, CollabFilmNetwork.SERVER_FILM_STRUCTURE_SNAPSHOT, film.toData(), (buf) ->
        {
            buf.writeUtf(filmId);
            buf.writeUtf(CollabFilmCache.getFilmBranch(filmId));
        });
    }

    public static void sendRecordingBaselineSnapshot(String filmId, Film film)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || film == null)
        {
            return;
        }

        /* The finished take names its replay by uid: every replay has one before the server holds the baseline */
        for (Replay replay : film.replays.getList())
        {
            replay.ensureUid();
        }

        CRUSHER.send((Player) Minecraft.getInstance().player, CollabFilmNetwork.SERVER_RECORDING_BASELINE_SNAPSHOT, film.toData(), (buf) ->
        {
            buf.writeUtf(filmId);
            buf.writeUtf(CollabFilmCache.getFilmBranch(filmId));
        });
    }

    public static void sendRecordingFinished(String filmId, int replayIndex, Replay replay)
    {
        if (replay == null)
        {
            return;
        }

        replay.ensureUid();
        sendRecordingFinishedData(filmId, replayIndex, replay.toData());
    }

    public static void sendRecordingFinishedData(String filmId, int replayIndex, BaseType replayData)
    {
        if (!isConnected() || filmId == null || filmId.isEmpty() || replayData == null)
        {
            return;
        }

        CRUSHER.send((Player) Minecraft.getInstance().player, CollabFilmNetwork.SERVER_RECORDING_FINISHED, replayData, (buf) ->
        {
            buf.writeUtf(filmId);
            buf.writeUtf(CollabFilmCache.getFilmBranch(filmId));
            buf.writeInt(replayIndex);
        });
    }

    public static void reset()
    {
        CRUSHER.reset();
        CollabPresenceClient.reset();
        CollabFilmCache.reset();
        CollabEditSyncQueue.reset();
        CollabFilmSnapshotClient.reset();
        CollabRecordingSync.reset();
    }

    static CompressedClientPacketCrusher crusher()
    {
        return CRUSHER;
    }

    static void send(Identifier channel, FriendlyByteBuf buf)
    {
        if (!isConnected())
        {
            return;
        }

        ClientPackets.send(channel, buf);
    }

    private CollabFilmClientNetwork()
    {}
}
