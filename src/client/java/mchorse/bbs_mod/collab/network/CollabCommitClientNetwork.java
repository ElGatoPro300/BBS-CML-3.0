package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.commits.CommitColors;
import mchorse.bbs_mod.collab.commits.CommitUi;
import mchorse.bbs_mod.collab.commits.FilmCommit;
import mchorse.bbs_mod.collab.commits.FilmCommitClient;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.film.CollabFilmSyncClient;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.FriendlyByteBuf;

import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side Fabric networking handlers and senders for film commits, branch switches,
 * commit colours, rollback, and squash actions.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabCommitClientNetwork
{
    private static final long COMMIT_COLOR_DEBOUNCE_MS = 250L;

    private static final Map<String, Map<UUID, String>> COMMIT_SELECTIONS = new ConcurrentHashMap<>();
    private static final Map<String, Map<UUID, String>> PLAYER_COMMIT_POSITIONS = new ConcurrentHashMap<>();
    private static final Set<String> MIGRATED_LEGACY_COLORS = ConcurrentHashMap.newKeySet();
    private static final Map<String, PendingCommitColor> PENDING_COMMIT_COLORS = new ConcurrentHashMap<>();

    private static volatile long pendingCommitColorAt;

    private static final class PendingCommitColor
    {
        final String filmId;
        final String commitId;
        final int color;

        PendingCommitColor(String filmId, String commitId, int color)
        {
            this.filmId = filmId;
            this.commitId = commitId;
            this.color = color;
        }
    }

    public static void registerClient()
    {
        registerStateReceivers();
        registerMutationReceivers();
    }

    private static void registerStateReceivers()
    {
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_FILM_BRANCH_STATE), (payload, context) ->
            handleFilmBranchStatePacket(context.client(), payload.asPacketByteBuf())
        );

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_FILM_BRANCH), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            String filmId = buf.readUtf();
            String branch = buf.readUtf(FilmCommit.MAX_BRANCH * 2);

            context.client().execute(() -> CollabFilmSyncClient.handleFilmBranchLabel(filmId, branch));
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_INDEX), (payload, context) ->
            handleCommitIndexPacket(context.client(), payload.asPacketByteBuf())
        );

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMITS), (payload, context) ->
            handleCommitsPacket(context.client(), payload.asPacketByteBuf())
        );

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_ADDED), (payload, context) ->
            handleCommitAddedPacket(context.client(), payload.asPacketByteBuf())
        );

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_DIFF), (payload, context) ->
            handleCommitDiffPacket(context.client(), payload.asPacketByteBuf())
        );

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_HEAD), (payload, context) ->
            handleCommitHeadPacket(context.client(), payload.asPacketByteBuf())
        );
    }

    private static void registerMutationReceivers()
    {
        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_RENAMED), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            String filmId = buf.readUtf();
            String commitId = buf.readUtf();
            String message = buf.readUtf(1024);

            context.client().execute(() -> FilmCommitClient.renameCommit(filmId, commitId, message));
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_COLOR), (payload, context) ->
        {
            FriendlyByteBuf buf = payload.asPacketByteBuf();
            String filmId = buf.readUtf(512);
            String commitId = buf.readUtf(64);
            int color = buf.readInt();

            context.client().execute(() ->
            {
                FilmCommitClient.setColor(filmId, commitId, color);
                CommitColors.set(filmId, commitId, color);
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_SELECTIONS), (payload, context) ->
            handleCommitSelectionsPacket(context.client(), payload.asPacketByteBuf())
        );

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_PLAYER_COMMIT_POSITIONS), (payload, context) ->
            handlePlayerCommitPositionsPacket(context.client(), payload.asPacketByteBuf())
        );

        ClientPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.CLIENT_COMMIT_REJECTED), (payload, context) ->
        {
            int reason = payload.asPacketByteBuf().readByte();

            context.client().execute(() -> CommitUi.showRejected(reason));
        });
    }

    public static void sendCommitIndex()
    {
        if (!CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_INDEX, new FriendlyByteBuf(Unpooled.buffer()));
    }

    public static void sendCommitsQuery(String filmId)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMITS_QUERY, buf);
    }

    public static void sendCommitDiff(String filmId, String commitId)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || commitId == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(commitId);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_DIFF, buf);
    }

    public static void sendCommitHead(String filmId)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_HEAD, buf);
    }

    public static void sendCommitSelection(String filmId, String commitId)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || filmId.isEmpty())
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(commitId == null ? "" : commitId);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_SELECTION, buf);
    }

    public static void sendCommitRename(String filmId, String commitId, String message)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || commitId == null || message == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(commitId);
        buf.writeUtf(message);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_RENAME, buf);
    }

    public static void queueCommitColor(String filmId, String commitId, int color)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || commitId == null)
        {
            return;
        }

        PENDING_COMMIT_COLORS.put(filmId + '\t' + commitId, new PendingCommitColor(filmId, commitId, Colors.opaque(color)));
        pendingCommitColorAt = System.currentTimeMillis();
    }

    public static void tickCommitColors()
    {
        if (PENDING_COMMIT_COLORS.isEmpty() || System.currentTimeMillis() - pendingCommitColorAt < COMMIT_COLOR_DEBOUNCE_MS)
        {
            return;
        }

        List<PendingCommitColor> batch = new ArrayList<>(PENDING_COMMIT_COLORS.values());

        PENDING_COMMIT_COLORS.clear();

        for (PendingCommitColor pending : batch)
        {
            sendCommitColor(pending.filmId, pending.commitId, pending.color);
        }
    }

    public static void sendCommitColor(String filmId, String commitId, int color)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || commitId == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(commitId);
        buf.writeInt(color);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_COLOR, buf);
    }

    public static void sendCommitRevert(String filmId, String commitId, int mode)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || commitId == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(commitId);
        buf.writeByte(mode);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_REVERT, buf);
    }

    public static void sendCommitSquash(String filmId, String commitId)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || commitId == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(commitId);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_COMMIT_SQUASH, buf);
    }

    public static void sendCommitCreate(String filmId, String message, String branch, Film film)
    {
        Minecraft mc = Minecraft.getInstance();

        if (!CollabFilmClientNetwork.isConnected() || filmId == null || mc.player == null)
        {
            return;
        }

        boolean live = film != null && filmId.equals(film.getId());
        byte[] payload = live ? DataStorageUtils.writeToBytes(film.toData()) : new byte[0];

        CollabFilmClientNetwork.crusher().send(mc.player, CollabCommitNetwork.SERVER_COMMIT_CREATE, payload, (buf) ->
        {
            buf.writeUtf(filmId);
            buf.writeUtf(message == null ? "" : message);
            buf.writeUtf(branch == null ? "" : branch);
        });
    }

    public static void sendBranchCreate(String filmId, String name, String commitId)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || name == null)
        {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(name);
        buf.writeUtf(commitId == null ? "" : commitId);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_BRANCH_CREATE, buf);
    }

    public static void sendBranchCheckout(String filmId, String branch)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || branch == null)
        {
            return;
        }

        CollabFilmCache.markPendingCheckout(filmId, branch);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        buf.writeUtf(filmId);
        buf.writeUtf(branch);
        CollabFilmClientNetwork.send(CollabCommitNetwork.SERVER_BRANCH_CHECKOUT, buf);
    }

    public static List<UUID> commitWatchers(String filmId, String commitId)
    {
        Map<UUID, String> selections = filmId == null ? null : COMMIT_SELECTIONS.get(filmId);

        if (selections == null || commitId == null || commitId.isEmpty())
        {
            return Collections.emptyList();
        }

        List<UUID> watchers = new ArrayList<>();

        for (Map.Entry<UUID, String> entry : selections.entrySet())
        {
            if (commitId.equals(entry.getValue()))
            {
                watchers.add(entry.getKey());
            }
        }

        return watchers;
    }

    public static List<UUID> commitPositions(String filmId, String commitId)
    {
        Map<UUID, String> positions = filmId == null ? null : PLAYER_COMMIT_POSITIONS.get(filmId);

        if (positions == null || commitId == null || commitId.isEmpty())
        {
            return Collections.emptyList();
        }

        List<UUID> players = new ArrayList<>();

        for (Map.Entry<UUID, String> entry : positions.entrySet())
        {
            if (commitId.equals(entry.getValue()))
            {
                players.add(entry.getKey());
            }
        }

        return players;
    }

    public static String playerName(UUID uuid)
    {
        try
        {
            Minecraft mc = Minecraft.getInstance();

            if (uuid == null || mc.getConnection() == null)
            {
                return "";
            }

            PlayerInfo entry = mc.getConnection().getPlayerInfo(uuid);

            return entry == null ? "" : entry.getProfile().name();
        }
        catch (Exception ignored)
        {
            return "";
        }
    }

    public static void reset()
    {
        COMMIT_SELECTIONS.clear();
        PLAYER_COMMIT_POSITIONS.clear();
        MIGRATED_LEGACY_COLORS.clear();
        PENDING_COMMIT_COLORS.clear();
        pendingCommitColorAt = 0L;
        FilmCommitClient.reset();
    }

    private static void handleFilmBranchStatePacket(Minecraft client, FriendlyByteBuf buf)
    {
        CollabFilmClientNetwork.crusher().receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readUtf();
            String branch = packetByteBuf.readUtf(FilmCommit.MAX_BRANCH * 2);
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data == null || !data.isMap())
            {
                return;
            }

            client.execute(() -> CollabFilmSyncClient.handleFilmBranchState(filmId, branch, data));
        });
    }

    private static void handleCommitIndexPacket(Minecraft client, FriendlyByteBuf buf)
    {
        CollabFilmClientNetwork.crusher().receive(buf, (bytes, packetByteBuf) ->
        {
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data != null && data.isMap())
            {
                client.execute(() -> FilmCommitClient.setIndex(data.asMap()));
            }
        });
    }

    private static void handleCommitsPacket(Minecraft client, FriendlyByteBuf buf)
    {
        CollabFilmClientNetwork.crusher().receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readUtf();
            String branch = packetByteBuf.isReadable() ? packetByteBuf.readUtf(FilmCommit.MAX_BRANCH * 2) : "";
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data == null || !data.isMap())
            {
                return;
            }

            client.execute(() ->
            {
                FilmCommitClient.setGraph(filmId, data.asMap());

                if (branch != null && !branch.isEmpty())
                {
                    FilmCommitClient.setCurrentBranch(filmId, branch);
                    CollabFilmSyncClient.handleFilmBranchLabel(filmId, branch);
                }

                migrateLegacyCommitColors(filmId);
            });
        });
    }

    private static void handleCommitAddedPacket(Minecraft client, FriendlyByteBuf buf)
    {
        CollabFilmClientNetwork.crusher().receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readUtf();
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data != null && data.isMap())
            {
                client.execute(() -> FilmCommitClient.addCommit(filmId, data.asMap()));
            }
        });
    }

    private static void handleCommitDiffPacket(Minecraft client, FriendlyByteBuf buf)
    {
        CollabFilmClientNetwork.crusher().receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readUtf();
            String commitId = packetByteBuf.readUtf();
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data != null && data.isMap())
            {
                client.execute(() -> FilmCommitClient.setDiff(filmId, commitId, data.asMap()));
            }
        });
    }

    private static void handleCommitHeadPacket(Minecraft client, FriendlyByteBuf buf)
    {
        CollabFilmClientNetwork.crusher().receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readUtf();
            String head = packetByteBuf.readUtf();
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data != null && data.isMap())
            {
                client.execute(() -> FilmCommitClient.setHead(filmId, head, data.asMap()));
            }
        });
    }

    private static void handleCommitSelectionsPacket(Minecraft client, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf(512);
        int count = buf.readInt();
        Map<UUID, String> selections = new HashMap<>();

        for (int i = 0; i < count && i < 256; i++)
        {
            selections.put(buf.readUUID(), buf.readUtf(64));
        }

        client.execute(() ->
        {
            if (selections.isEmpty())
            {
                COMMIT_SELECTIONS.remove(filmId);
            }
            else
            {
                COMMIT_SELECTIONS.put(filmId, new ConcurrentHashMap<>(selections));
            }
        });
    }

    private static void handlePlayerCommitPositionsPacket(Minecraft client, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf(512);
        int count = buf.readInt();
        Map<UUID, String> positions = new HashMap<>();

        for (int i = 0; i < count && i < 256; i++)
        {
            positions.put(buf.readUUID(), buf.readUtf(64));
        }

        client.execute(() ->
        {
            if (positions.isEmpty())
            {
                PLAYER_COMMIT_POSITIONS.remove(filmId);
            }
            else
            {
                PLAYER_COMMIT_POSITIONS.put(filmId, new ConcurrentHashMap<>(positions));
            }
        });
    }

    private static void migrateLegacyCommitColors(String filmId)
    {
        if (filmId == null || filmId.isEmpty() || !MIGRATED_LEGACY_COLORS.add(filmId))
        {
            return;
        }

        FilmCommitClient.Graph graph = FilmCommitClient.graph(filmId);

        if (graph == null)
        {
            return;
        }

        for (FilmCommit commit : graph.commits)
        {
            if (commit.color == 0 && CommitColors.has(filmId, commit.id))
            {
                int legacy = CommitColors.get(filmId, commit.id);

                FilmCommitClient.setColor(filmId, commit.id, legacy);
                sendCommitColor(filmId, commit.id, legacy);
            }
        }
    }

    private CollabCommitClientNetwork()
    {}
}
