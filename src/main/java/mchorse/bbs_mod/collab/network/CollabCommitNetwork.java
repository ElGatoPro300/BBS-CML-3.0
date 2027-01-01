package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.commits.FilmBranchStore;
import mchorse.bbs_mod.collab.commits.FilmCommit;
import mchorse.bbs_mod.collab.commits.FilmCommitService;
import mchorse.bbs_mod.collab.commits.FilmCommitStorage;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabFilmWriteGuard;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ServerNetwork;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Server network registry and packet router for per-film commit graphs, diffs, branches,
 * personal branch checkouts, rollbacks, and squashes.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabCommitNetwork
{
    public static final ResourceLocation CLIENT_FILM_BRANCH_STATE = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_branch_state");
    public static final ResourceLocation CLIENT_FILM_BRANCH = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_film_branch");
    public static final ResourceLocation CLIENT_COMMITS = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commits");
    public static final ResourceLocation CLIENT_COMMIT_INDEX = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_index");
    public static final ResourceLocation CLIENT_COMMIT_ADDED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_added");
    public static final ResourceLocation CLIENT_COMMIT_DIFF = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_diff");
    public static final ResourceLocation CLIENT_COMMIT_RENAMED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_renamed");
    public static final ResourceLocation CLIENT_COMMIT_COLOR = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_color");
    public static final ResourceLocation CLIENT_COMMIT_SELECTIONS = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_selections");
    public static final ResourceLocation CLIENT_PLAYER_COMMIT_POSITIONS = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_player_commit_positions");
    public static final ResourceLocation CLIENT_COMMIT_REJECTED = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_rejected");
    public static final ResourceLocation CLIENT_COMMIT_HEAD = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_head");

    public static final ResourceLocation SERVER_COMMITS_QUERY = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commits_query_c2s");
    public static final ResourceLocation SERVER_COMMIT_INDEX = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_index_c2s");
    public static final ResourceLocation SERVER_COMMIT_DIFF = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_diff_c2s");
    public static final ResourceLocation SERVER_COMMIT_HEAD = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_head_c2s");
    public static final ResourceLocation SERVER_COMMIT_RENAME = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_rename_c2s");
    public static final ResourceLocation SERVER_COMMIT_SELECTION = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_selection_c2s");
    public static final ResourceLocation SERVER_COMMIT_COLOR = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_color_c2s");
    public static final ResourceLocation SERVER_COMMIT_REVERT = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_revert_c2s");
    public static final ResourceLocation SERVER_COMMIT_SQUASH = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_squash_c2s");
    public static final ResourceLocation SERVER_COMMIT_CREATE = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_commit_create_c2s");
    public static final ResourceLocation SERVER_BRANCH_CREATE = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_branch_create_c2s");
    public static final ResourceLocation SERVER_BRANCH_CHECKOUT = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "collab_branch_checkout_c2s");

    private static final long BRANCH_DATA_FRESH_MS = 3000L;

    private static final ConcurrentHashMap<UUID, CommitSelection> PLAYER_COMMIT_SELECTIONS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, String> LAST_BRANCH_STATE_SENT = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Long> LAST_BRANCH_STATE_AT = new ConcurrentHashMap<>();

    private static volatile Predicate<UUID> playerInCoopPredicate;

    private record CommitSelection(String filmId, String commitId)
    {}

    public static void setPlayerInCoopPredicate(Predicate<UUID> predicate)
    {
        playerInCoopPredicate = predicate;
    }

    public static void registerServer()
    {
        FilmBranchStore.install();

        ServerNetwork.registerS2C(CLIENT_FILM_BRANCH_STATE);
        ServerNetwork.registerS2C(CLIENT_FILM_BRANCH);
        ServerNetwork.registerS2C(CLIENT_COMMITS);
        ServerNetwork.registerS2C(CLIENT_COMMIT_INDEX);
        ServerNetwork.registerS2C(CLIENT_COMMIT_ADDED);
        ServerNetwork.registerS2C(CLIENT_COMMIT_DIFF);
        ServerNetwork.registerS2C(CLIENT_COMMIT_RENAMED);
        ServerNetwork.registerS2C(CLIENT_COMMIT_COLOR);
        ServerNetwork.registerS2C(CLIENT_COMMIT_SELECTIONS);
        ServerNetwork.registerS2C(CLIENT_PLAYER_COMMIT_POSITIONS);
        ServerNetwork.registerS2C(CLIENT_COMMIT_REJECTED);
        ServerNetwork.registerS2C(CLIENT_COMMIT_HEAD);

        ServerNetwork.registerC2S(SERVER_COMMITS_QUERY);
        ServerNetwork.registerC2S(SERVER_COMMIT_INDEX);
        ServerNetwork.registerC2S(SERVER_COMMIT_DIFF);
        ServerNetwork.registerC2S(SERVER_COMMIT_HEAD);
        ServerNetwork.registerC2S(SERVER_COMMIT_RENAME);
        ServerNetwork.registerC2S(SERVER_COMMIT_SELECTION);
        ServerNetwork.registerC2S(SERVER_COMMIT_COLOR);
        ServerNetwork.registerC2S(SERVER_COMMIT_REVERT);
        ServerNetwork.registerC2S(SERVER_COMMIT_SQUASH);
        ServerNetwork.registerC2S(SERVER_COMMIT_CREATE);
        ServerNetwork.registerC2S(SERVER_BRANCH_CREATE);
        ServerNetwork.registerC2S(SERVER_BRANCH_CHECKOUT);

        CollabCommitReceivers.register();
    }

    static boolean isPlayerInCoop(UUID playerId)
    {
        Predicate<UUID> predicate = playerInCoopPredicate;

        return predicate != null && playerId != null && predicate.test(playerId);
    }

    static void updateCommitSelection(MinecraftServer server, UUID playerId, String filmId, String commitId)
    {
        if (commitId.isEmpty() || filmId.isEmpty() || FilmCommitService.branchOfCommit(filmId, commitId) == null)
        {
            CommitSelection removed = PLAYER_COMMIT_SELECTIONS.remove(playerId);

            if (removed != null)
            {
                broadcastCommitSelections(server, removed.filmId());
            }

            return;
        }

        CommitSelection previous = PLAYER_COMMIT_SELECTIONS.put(playerId, new CommitSelection(filmId, commitId));

        if (previous != null && !previous.filmId().equals(filmId))
        {
            broadcastCommitSelections(server, previous.filmId());
        }

        broadcastCommitSelections(server, filmId);
    }

    public static void onPlayerJoin(MinecraftServer server, ServerPlayer joining)
    {
        if (server == null || joining == null)
        {
            return;
        }

        sendAllCommitSelections(joining);
        sendAllPlayerCommitPositions(server, joining);
    }

    public static void onPlayerDisconnect(MinecraftServer server, ServerPlayer player, String prevEditingFilm, String prevScreenFilm)
    {
        if (server == null || player == null)
        {
            return;
        }

        UUID playerId = player.getUUID();

        LAST_BRANCH_STATE_SENT.remove(playerId);
        LAST_BRANCH_STATE_AT.remove(playerId);

        CommitSelection gone = PLAYER_COMMIT_SELECTIONS.remove(playerId);

        if (gone != null)
        {
            broadcastCommitSelections(server, gone.filmId());
        }

        if (prevEditingFilm != null && !prevEditingFilm.isEmpty())
        {
            broadcastPlayerCommitPositions(server, prevEditingFilm);
        }

        if (prevScreenFilm != null && !prevScreenFilm.isEmpty() && !prevScreenFilm.equals(prevEditingFilm))
        {
            broadcastPlayerCommitPositions(server, prevScreenFilm);
        }
    }

    public static void onServerStopping()
    {
        FilmBranchStore.saveAll();
    }

    public static void onServerStopped()
    {
        PLAYER_COMMIT_SELECTIONS.clear();
        LAST_BRANCH_STATE_SENT.clear();
        LAST_BRANCH_STATE_AT.clear();
        FilmCommitStorage.unload();
        FilmBranchStore.unload();
    }

    public static void onFilmDeleted(MinecraftServer server, String filmId)
    {
        FilmCommitStorage.deleteFilm(filmId);
        FilmBranchStore.forgetFilm(filmId);
        PLAYER_COMMIT_SELECTIONS.entrySet().removeIf((entry) -> filmId.equals(entry.getValue().filmId()));
        broadcastCommitSelections(server, filmId);
    }

    public static void onFilmRenamed(MinecraftServer server, String oldId, String newId)
    {
        FilmCommitStorage.renameFilm(oldId, newId);
        FilmBranchStore.renameFilm(oldId, newId);

        for (Map.Entry<UUID, CommitSelection> entry : PLAYER_COMMIT_SELECTIONS.entrySet())
        {
            if (oldId.equals(entry.getValue().filmId()))
            {
                PLAYER_COMMIT_SELECTIONS.put(entry.getKey(), new CommitSelection(newId, entry.getValue().commitId()));
            }
        }

        broadcastCommitSelections(server, oldId);
        broadcastCommitSelections(server, newId);
        broadcastPlayerCommitPositions(server, oldId);
        broadcastPlayerCommitPositions(server, newId);
    }

    public static void markBranchStateDelivered(ServerPlayer player, String filmId, String branch)
    {
        if (player == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        LAST_BRANCH_STATE_SENT.put(player.getUUID(), branchKey(filmId, branch));
        LAST_BRANCH_STATE_AT.put(player.getUUID(), Long.valueOf(System.currentTimeMillis()));
    }

    public static void syncFilmBranchState(MinecraftServer server, ServerPlayer player, String filmId)
    {
        if (server == null || player == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        String branch = FilmBranchStore.playerBranch(filmId, player.getUUID());
        String key = branchKey(filmId, branch);
        Long at = LAST_BRANCH_STATE_AT.get(player.getUUID());
        boolean fresh = key.equals(LAST_BRANCH_STATE_SENT.get(player.getUUID()))
            && at != null
            && System.currentTimeMillis() - at.longValue() <= BRANCH_DATA_FRESH_MS;

        /* The only editor already has the film it loaded: see CollabFilmServer#isSoloHost */
        if (fresh || CollabFilmServer.isSoloHost(server))
        {
            sendFilmBranchMeta(server, player, filmId, branch);
        }
        else
        {
            sendFilmBranchState(server, player, filmId);
        }
    }

    public static void sendFilmBranchState(MinecraftServer server, ServerPlayer player, String filmId)
    {
        if (server == null || player == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        String branch = FilmBranchStore.playerBranch(filmId, player.getUUID());
        MapType data = FilmBranchStore.workingData(filmId, branch);

        if (data != null)
        {
            sendFilmBranchStateTo(player, filmId, branch, data);
            markBranchStateDelivered(player, filmId, branch);
        }

        sendFilmBranchMeta(server, player, filmId, branch);
    }

    public static void sendBranchFilmTo(ServerPlayer player, String filmId, String branch)
    {
        if (player == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        MapType data;

        try
        {
            data = FilmBranchStore.workingData(filmId, branch);
        }
        catch (RuntimeException exception)
        {
            return;
        }

        if (data == null)
        {
            return;
        }

        sendFilmBranchStateTo(player, filmId, branch, data);
        markBranchStateDelivered(player, filmId, branch);
    }

    public static boolean prepareCoopBranchSwitch(MinecraftServer server, ServerPlayer player, String filmId, String targetBranch, MapType incomingData, String sentBranch)
    {
        if (server == null || player == null || filmId == null || filmId.isEmpty() || targetBranch == null || targetBranch.isEmpty())
        {
            return false;
        }

        String current = FilmBranchStore.playerBranch(filmId, player.getUUID());
        MapType filteredIncoming = incomingData;

        if (filteredIncoming != null && sentBranch != null && !sentBranch.isEmpty() && !sentBranch.equals(current))
        {
            filteredIncoming = null;
        }

        if (targetBranch.equals(current))
        {
            return true;
        }

        if (CollabFilmWriteGuard.isExtraLocked(filmId, current))
        {
            return false;
        }

        MapType data = filteredIncoming != null ? filteredIncoming : FilmBranchStore.workingData(filmId, current);

        if (data == null)
        {
            return false;
        }

        String authorName = player.getGameProfile().getName();
        FilmCommit commit = FilmCommitService.commit(
            filmId,
            data,
            player.getUUID().toString(),
            authorName,
            System.currentTimeMillis(),
            "\u0001coop_switch:" + targetBranch,
            current
        );

        if (commit != null || filteredIncoming != null)
        {
            CollabFilmServer.saveBranchDataNow(filmId, current, data);
        }

        if (commit != null)
        {
            broadcastCommitAdded(server, filmId, commit);
            BehaviorLogManager.record(player, BehaviorType.EDIT.id, BehaviorType.SUB_EDIT_FILM, filmId,
                new ArrayList<>(), Map.of("commit", commit.id, "branch", current, "coop", "accept"));
        }

        if (!FilmBranchStore.setBranch(filmId, player.getUUID(), targetBranch) || !targetBranch.equals(FilmBranchStore.playerBranch(filmId, player.getUUID())))
        {
            return false;
        }

        CollabPresenceServer.onPlayerBranchCheckout(server, player, filmId, targetBranch);
        sendFilmBranchState(server, player, filmId);
        broadcastPlayerCommitPositions(server, filmId);
        player.displayClientMessage(Component.translatable("bbs.collab.coop.notify.branch_switched", current, targetBranch).withStyle(ChatFormatting.GREEN), false);

        return true;
    }

    public static void commitAfterSave(MinecraftServer server, ServerPlayer player, String filmId, String branch, MapType merged)
    {
        if (server == null || player == null || filmId == null || merged == null)
        {
            return;
        }

        FilmCommit commit = FilmCommitService.commit(
            filmId,
            merged,
            player.getUUID().toString(),
            player.getGameProfile().getName(),
            System.currentTimeMillis(),
            "",
            branch
        );

        if (commit == null)
        {
            return;
        }

        broadcastCommitAdded(server, filmId, commit);
        broadcastPlayerCommitPositions(server, filmId);
    }

    public static void broadcastPlayerCommitPositions(MinecraftServer server, String filmId)
    {
        if (server == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        for (ServerPlayer recipient : server.getPlayerList().getPlayers())
        {
            sendPlayerCommitPositionsTo(server, recipient, filmId);
        }
    }

    public static void broadcastCommitAdded(MinecraftServer server, String filmId, FilmCommit commit)
    {
        if (server == null || commit == null)
        {
            return;
        }

        byte[] bytes = DataStorageUtils.writeToBytes(commit.toData());

        for (ServerPlayer recipient : server.getPlayerList().getPlayers())
        {
            CollabFilmNetwork.sendCompressed(recipient, CLIENT_COMMIT_ADDED, bytes, (out) -> out.writeUtf(filmId));
        }
    }

    private static void sendFilmBranchMeta(MinecraftServer server, ServerPlayer player, String filmId, String branch)
    {
        sendFilmBranchLabel(player, filmId, branch);
        sendCommits(player, FilmCommitService.list(filmId), filmId, branch);
        sendCommitSelectionsTo(player, filmId);
        sendPlayerCommitPositionsTo(server, player, filmId);
    }

    private static void sendFilmBranchLabel(ServerPlayer player, String filmId, String branch)
    {
        FriendlyByteBuf buf = PacketByteBufs.create();

        buf.writeUtf(filmId);
        buf.writeUtf(branch == null ? "" : branch);
        CollabFilmNetwork.send(player, CLIENT_FILM_BRANCH, buf);
    }

    private static void sendFilmBranchStateTo(ServerPlayer player, String filmId, String branch, MapType data)
    {
        byte[] bytes = DataStorageUtils.writeToBytes(data);

        CollabFilmNetwork.sendCompressed(player, CLIENT_FILM_BRANCH_STATE, bytes, (out) ->
        {
            out.writeUtf(filmId);
            out.writeUtf(branch == null ? "" : branch);
        });
    }

    static void broadcastCommits(MinecraftServer server, String filmId, MapType graph)
    {
        for (ServerPlayer recipient : server.getPlayerList().getPlayers())
        {
            sendCommits(recipient, graph, filmId, FilmBranchStore.playerBranch(filmId, recipient.getUUID()));
        }
    }

    static void sendCommits(ServerPlayer recipient, MapType graph, String filmId, String branch)
    {
        MapType base = graph == null ? emptyGraph(filmId) : graph;
        MapType perPlayer = new MapType();
        String branchValue = branch == null ? "" : branch;
        String head = FilmCommitService.branchHead(filmId, branchValue);

        perPlayer.combine(base);
        perPlayer.putString("current", branchValue);
        perPlayer.putString("head", head == null ? "" : head);

        byte[] bytes = DataStorageUtils.writeToBytes(perPlayer);

        CollabFilmNetwork.sendCompressed(recipient, CLIENT_COMMITS, bytes, (out) ->
        {
            out.writeUtf(filmId);
            out.writeUtf(branchValue);
        });
    }

    static void broadcastCommitRenamed(MinecraftServer server, String filmId, String commitId, String message)
    {
        for (ServerPlayer recipient : server.getPlayerList().getPlayers())
        {
            FriendlyByteBuf out = PacketByteBufs.create();

            out.writeUtf(filmId);
            out.writeUtf(commitId);
            out.writeUtf(message);
            CollabFilmNetwork.send(recipient, CLIENT_COMMIT_RENAMED, out);
        }
    }

    static void broadcastCommitColor(MinecraftServer server, String filmId, String commitId, int color)
    {
        for (ServerPlayer recipient : server.getPlayerList().getPlayers())
        {
            FriendlyByteBuf out = PacketByteBufs.create();

            out.writeUtf(filmId);
            out.writeUtf(commitId);
            out.writeInt(color);
            CollabFilmNetwork.send(recipient, CLIENT_COMMIT_COLOR, out);
        }
    }

    private static void broadcastCommitSelections(MinecraftServer server, String filmId)
    {
        if (server == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        for (ServerPlayer recipient : server.getPlayerList().getPlayers())
        {
            sendCommitSelectionsTo(recipient, filmId);
        }
    }

    static void sendCommitSelectionsTo(ServerPlayer recipient, String filmId)
    {
        List<Map.Entry<UUID, CommitSelection>> entries = new ArrayList<>();

        for (Map.Entry<UUID, CommitSelection> entry : PLAYER_COMMIT_SELECTIONS.entrySet())
        {
            if (filmId.equals(entry.getValue().filmId()))
            {
                entries.add(entry);
            }
        }

        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeUtf(filmId);
        out.writeInt(entries.size());

        for (Map.Entry<UUID, CommitSelection> entry : entries)
        {
            out.writeUUID(entry.getKey());
            out.writeUtf(entry.getValue().commitId());
        }

        CollabFilmNetwork.send(recipient, CLIENT_COMMIT_SELECTIONS, out);
    }

    private static void sendAllCommitSelections(ServerPlayer player)
    {
        Set<String> films = new HashSet<>();

        for (CommitSelection selection : PLAYER_COMMIT_SELECTIONS.values())
        {
            films.add(selection.filmId());
        }

        for (String filmId : films)
        {
            sendCommitSelectionsTo(player, filmId);
        }
    }

    static void sendPlayerCommitPositionsTo(MinecraftServer server, ServerPlayer recipient, String filmId)
    {
        Map<UUID, String> positions = new LinkedHashMap<>();

        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            UUID uuid = player.getUUID();

            if (!CollabPresenceServer.isTrackingFilm(uuid, filmId))
            {
                continue;
            }

            String branch = FilmBranchStore.playerBranch(filmId, uuid);
            String head = FilmCommitService.branchHead(filmId, branch);

            if (head != null && !head.isEmpty())
            {
                positions.put(uuid, head);
            }
        }

        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeUtf(filmId);
        out.writeInt(positions.size());

        for (Map.Entry<UUID, String> entry : positions.entrySet())
        {
            out.writeUUID(entry.getKey());
            out.writeUtf(entry.getValue());
        }

        CollabFilmNetwork.send(recipient, CLIENT_PLAYER_COMMIT_POSITIONS, out);
    }

    private static void sendAllPlayerCommitPositions(MinecraftServer server, ServerPlayer recipient)
    {
        for (String filmId : CollabPresenceServer.getAllTrackedFilms())
        {
            sendPlayerCommitPositionsTo(server, recipient, filmId);
        }
    }

    static void rejectCommit(ServerPlayer player, int reason)
    {
        FriendlyByteBuf out = PacketByteBufs.create();

        out.writeByte(reason);
        CollabFilmNetwork.send(player, CLIENT_COMMIT_REJECTED, out);
    }

    static MapType emptyGraph(String filmId)
    {
        MapType graph = new MapType();

        graph.putString("film", filmId);
        graph.putString("head", "");
        graph.put("commits", new ListType());
        graph.put("branches", new MapType());

        return graph;
    }

    static MapType readFilmPayload(byte[] bytes)
    {
        if (bytes == null || bytes.length == 0)
        {
            return null;
        }

        BaseType data = DataStorageUtils.readFromBytes(bytes);

        return data != null && data.isMap() ? data.asMap() : null;
    }

    private static String branchKey(String filmId, String branch)
    {
        return filmId + "|" + (branch == null || branch.isEmpty() ? FilmBranchStore.defaultBranchOf(filmId) : branch);
    }

    private CollabCommitNetwork()
    {}
}
