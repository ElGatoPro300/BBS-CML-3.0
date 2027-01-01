package mchorse.bbs_mod.collab.network;

import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.commits.FilmBranchStore;
import mchorse.bbs_mod.collab.commits.FilmCommit;
import mchorse.bbs_mod.collab.commits.FilmCommitService;
import mchorse.bbs_mod.collab.commits.FilmCommitStorage;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabFilmWriteGuard;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Map;

/**
 * Server-side query and mutation C2S packet handlers for commit graphs, diffs, branches,
 * personal branch checkouts, rollbacks, and squashes.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
final class CollabCommitReceivers
{
    static void register()
    {
        registerQueryReceivers();
        registerMutationReceivers();
    }

    private static void registerQueryReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMITS_QUERY),
            (payload, context) -> handleCommitsQuery(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_INDEX),
            (payload, context) -> handleCommitIndex(context.server(), context.player()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_DIFF),
            (payload, context) -> handleCommitDiff(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_HEAD),
            (payload, context) -> handleCommitHead(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_SELECTION),
            (payload, context) -> handleCommitSelection(context.server(), context.player(), payload.asPacketByteBuf()));
    }

    private static void registerMutationReceivers()
    {
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_RENAME),
            (payload, context) -> handleCommitRename(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_COLOR),
            (payload, context) -> handleCommitColor(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_REVERT),
            (payload, context) -> handleCommitRevert(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_SQUASH),
            (payload, context) -> handleCommitSquash(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_COMMIT_CREATE),
            (payload, context) -> handleCommitCreate(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_BRANCH_CREATE),
            (payload, context) -> handleBranchCreate(context.server(), context.player(), payload.asPacketByteBuf()));
        ServerPlayNetworking.registerGlobalReceiver(ServerNetwork.idFor(CollabCommitNetwork.SERVER_BRANCH_CHECKOUT),
            (payload, context) -> handleBranchCheckout(context.server(), context.player(), payload.asPacketByteBuf()));
    }

    private static void handleCommitIndex(MinecraftServer server, ServerPlayer player)
    {
        server.execute(() ->
        {
            byte[] bytes = DataStorageUtils.writeToBytes(FilmCommitStorage.index());

            CollabFilmNetwork.sendCompressed(player, CollabCommitNetwork.CLIENT_COMMIT_INDEX, bytes, (out) ->
            {});
        });
    }

    private static void handleCommitsQuery(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();

        server.execute(() ->
        {
            MapType graph = FilmCommitService.list(filmId);

            if (graph == null)
            {
                graph = CollabCommitNetwork.emptyGraph(filmId);
            }

            CollabCommitNetwork.sendCommits(player, graph, filmId, FilmBranchStore.playerBranch(filmId, player.getUUID()));
            CollabCommitNetwork.sendCommitSelectionsTo(player, filmId);
            CollabCommitNetwork.sendPlayerCommitPositionsTo(server, player, filmId);
        });
    }

    private static void handleCommitDiff(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();
        String commitId = buf.readUtf();

        server.execute(() ->
        {
            MapType diff = FilmCommitStorage.diff(filmId, commitId);

            if (diff == null)
            {
                return;
            }

            byte[] bytes = DataStorageUtils.writeToBytes(diff);

            CollabFilmNetwork.sendCompressed(player, CollabCommitNetwork.CLIENT_COMMIT_DIFF, bytes, (out) ->
            {
                out.writeUtf(filmId);
                out.writeUtf(commitId);
            });
        });
    }

    private static void handleCommitHead(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();

        server.execute(() ->
        {
            FilmCommitStorage.Store store = FilmCommitStorage.get(filmId);
            String branch = FilmBranchStore.playerBranch(filmId, player.getUUID());
            String head = store == null ? "" : store.branchHead(branch);
            String headValue = head == null ? "" : head;
            MapType data = store == null || headValue.isEmpty() ? new MapType() : FilmCommitStorage.snapshot(store, headValue);

            if (data == null)
            {
                data = new MapType();
            }

            byte[] bytes = DataStorageUtils.writeToBytes(data);

            CollabFilmNetwork.sendCompressed(player, CollabCommitNetwork.CLIENT_COMMIT_HEAD, bytes, (out) ->
            {
                out.writeUtf(filmId);
                out.writeUtf(headValue);
            });
        });
    }

    private static void handleCommitSelection(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf(512);
        String commitId = buf.readUtf(64);

        server.execute(() -> CollabCommitNetwork.updateCommitSelection(server, player.getUUID(), filmId, commitId));
    }

    private static void handleCommitRename(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();
        String commitId = buf.readUtf();
        String message = buf.readUtf(1024);

        server.execute(() ->
        {
            if (denyLockedFilm(server, player, filmId))
            {
                return;
            }

            String author = FilmCommitService.authorOf(filmId, commitId);

            if (author == null)
            {
                return;
            }

            if (!author.equals(player.getUUID().toString()) && !BehaviorLogManager.isManager(server, player))
            {
                return;
            }

            if (!FilmCommitService.rename(filmId, commitId, message))
            {
                return;
            }

            CollabCommitNetwork.broadcastCommitRenamed(server, filmId, commitId, message.trim());
        });
    }

    private static void handleCommitColor(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf(512);
        String commitId = buf.readUtf(64);
        int color = Colors.opaque(buf.readInt());

        server.execute(() ->
        {
            if (denyLockedFilm(server, player, filmId) || !FilmCommitService.setColor(filmId, commitId, color))
            {
                return;
            }

            CollabCommitNetwork.broadcastCommitColor(server, filmId, commitId, color);
        });
    }

    private static void handleCommitRevert(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();
        String commitId = buf.readUtf();
        byte mode = buf.readByte();

        server.execute(() ->
        {
            if (mode < 0 || mode > 3)
            {
                return;
            }

            String targetBranch = FilmCommitService.branchOfCommit(filmId, commitId);

            if (targetBranch == null || targetBranch.isEmpty()
                || !targetBranch.equals(FilmBranchStore.playerBranch(filmId, player.getUUID())))
            {
                return;
            }

            if (!CollabFilmWriteGuard.canWrite(player, filmId, targetBranch))
            {
                notifyFilmLockedIfNeeded(server, player, filmId);

                return;
            }

            MapType snapshot = FilmCommitService.rollback(filmId, commitId, mode);

            if (snapshot == null)
            {
                return;
            }

            Film film = new Film();

            film.setId(filmId);
            film.fromData(snapshot);

            MapType reverted = film.toData().asMap();

            CollabFilmServer.applyBranchStateNow(server, player, filmId, targetBranch, reverted);
            BehaviorLogManager.record(player, BehaviorType.EDIT.id, BehaviorType.SUB_EDIT_FILM, filmId, new ArrayList<>(),
                Map.of("commit", commitId, "rollback", String.valueOf(mode), "branch", targetBranch));
            CollabCommitNetwork.broadcastCommits(server, filmId, FilmCommitService.list(filmId));
            CollabFilmServer.broadcastFilmSaved(server, filmId, targetBranch, reverted, null);
            CollabPresenceServer.broadcastFilmSelections(server);
            CollabPresenceServer.broadcastReplaySelections(server, filmId);
            CollabCommitNetwork.broadcastPlayerCommitPositions(server, filmId);
        });
    }

    private static void handleCommitSquash(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();
        String commitId = buf.readUtf();

        server.execute(() ->
        {
            String targetBranch = FilmCommitService.branchOfCommit(filmId, commitId);

            if (targetBranch == null || targetBranch.isEmpty()
                || !targetBranch.equals(FilmBranchStore.playerBranch(filmId, player.getUUID())))
            {
                return;
            }

            if (!CollabFilmWriteGuard.canWrite(player, filmId, targetBranch))
            {
                notifyFilmLockedIfNeeded(server, player, filmId);

                return;
            }

            FilmCommit squashed = FilmCommitService.squash(
                filmId,
                commitId,
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                null
            );

            if (squashed == null)
            {
                player.displayClientMessage(Component.translatable("bbs.collab.commits.squash_rejected").withStyle(ChatFormatting.YELLOW), false);

                return;
            }

            CollabPresenceServer.recordEditorEntry(filmId, player.getUUID(), targetBranch);
            BehaviorLogManager.record(player, BehaviorType.EDIT.id, BehaviorType.SUB_EDIT_FILM, filmId, new ArrayList<>(),
                Map.of("commit", squashed.id, "squashed", commitId, "branch", targetBranch));
            CollabCommitNetwork.broadcastCommits(server, filmId, FilmCommitService.list(filmId));
            CollabCommitNetwork.broadcastPlayerCommitPositions(server, filmId);
        });
    }

    private static void handleCommitCreate(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        CollabFilmNetwork.crusher(player).receive(buf, (bytes, packetByteBuf) ->
        {
            String filmId = packetByteBuf.readUtf();
            String message = packetByteBuf.readUtf(240);
            String sentBranch = packetByteBuf.isReadable() ? packetByteBuf.readUtf(80) : "";
            MapType payload = CollabCommitNetwork.readFilmPayload(bytes);

            server.execute(() ->
            {
                if (CollabFilmServer.isFilmDeleted(filmId))
                {
                    CollabCommitNetwork.rejectCommit(player, 1);

                    return;
                }

                String branch = FilmBranchStore.playerBranch(filmId, player.getUUID());

                if (!sentBranch.isEmpty() && !sentBranch.equals(branch))
                {
                    return;
                }

                if (!CollabFilmWriteGuard.canWrite(player, filmId, branch))
                {
                    notifyFilmLockedIfNeeded(server, player, filmId);

                    return;
                }

                MapType data = payload != null ? payload : FilmBranchStore.workingData(filmId, branch);

                if (data == null)
                {
                    CollabCommitNetwork.rejectCommit(player, 1);

                    return;
                }

                FilmCommit commit = FilmCommitService.commit(
                    filmId,
                    data,
                    player.getUUID().toString(),
                    player.getGameProfile().getName(),
                    System.currentTimeMillis(),
                    message,
                    branch
                );

                if (commit == null)
                {
                    CollabCommitNetwork.rejectCommit(player, 0);

                    return;
                }

                CollabFilmServer.applyBranchStateNow(server, player, filmId, branch, data);
                BehaviorLogManager.record(player, BehaviorType.EDIT.id, BehaviorType.SUB_EDIT_FILM, filmId, new ArrayList<>(),
                    Map.of("commit", commit.id, "branch", branch));
                CollabCommitNetwork.broadcastCommitAdded(server, filmId, commit);
                CollabCommitNetwork.broadcastPlayerCommitPositions(server, filmId);
            });
        });
    }

    private static void handleBranchCreate(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();
        String name = buf.readUtf(80);
        String commitId = buf.readUtf();

        server.execute(() ->
        {
            if (CollabFilmServer.isFilmDeleted(filmId) || denyLockedFilm(server, player, filmId))
            {
                return;
            }

            if (FilmCommitService.createBranch(filmId, name, commitId))
            {
                CollabCommitNetwork.broadcastCommits(server, filmId, FilmCommitService.list(filmId));
            }
        });
    }

    private static void handleBranchCheckout(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readUtf();
        String branch = buf.readUtf(80);

        server.execute(() ->
        {
            if (CollabCommitNetwork.isPlayerInCoop(player.getUUID()))
            {
                sendCheckoutFailure(player, branch, "bbs.collab.commits.checkout_reason.in_coop");

                return;
            }

            FilmCommitStorage.Store store = FilmCommitStorage.get(filmId);

            if (store == null || (!store.branches.containsKey(branch) && !branch.equals(FilmBranchStore.defaultBranchOf(filmId))))
            {
                sendCheckoutFailure(player, branch, "bbs.collab.commits.checkout_reason.missing_branch");

                return;
            }

            if (CollabFilmWriteGuard.isExtraLocked(filmId, branch))
            {
                sendCheckoutFailure(player, branch, "bbs.collab.commits.checkout_reason.locked_coop");

                return;
            }

            if (denyLockedFilm(server, player, filmId))
            {
                sendCheckoutFailure(player, branch, "bbs.collab.commits.checkout_reason.locked_film");

                return;
            }

            if (!FilmBranchStore.setBranch(filmId, player.getUUID(), branch))
            {
                sendCheckoutFailure(player, branch, "bbs.collab.commits.checkout_reason.save_failed");

                return;
            }

            String actual = FilmBranchStore.playerBranch(filmId, player.getUUID());

            if (!branch.equals(actual))
            {
                player.displayClientMessage(Component.translatable("bbs.collab.commits.checkout_failed", branch,
                    Component.translatable("bbs.collab.commits.checkout_reason.mismatch", actual)).withStyle(ChatFormatting.YELLOW), false);

                return;
            }

            CollabPresenceServer.onPlayerBranchCheckout(server, player, filmId, branch);
            BehaviorLogManager.record(player, BehaviorType.EDIT.id, BehaviorType.SUB_EDIT_FILM, filmId, new ArrayList<>(), Map.of("branch", branch));
            player.displayClientMessage(Component.translatable("bbs.collab.commits.checkout_ok", branch).withStyle(ChatFormatting.GREEN), true);
            CollabCommitNetwork.sendFilmBranchState(server, player, filmId);
            CollabCommitNetwork.broadcastPlayerCommitPositions(server, filmId);
        });
    }

    private static void sendCheckoutFailure(ServerPlayer player, String branch, String reasonKey)
    {
        player.displayClientMessage(Component.translatable("bbs.collab.commits.checkout_failed", branch, Component.translatable(reasonKey)).withStyle(ChatFormatting.YELLOW), false);
    }

    private static boolean denyLockedFilm(MinecraftServer server, ServerPlayer player, String filmId)
    {
        if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
        {
            AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);

            return true;
        }

        return false;
    }

    private static void notifyFilmLockedIfNeeded(MinecraftServer server, ServerPlayer player, String filmId)
    {
        if (!AssetLockManager.canEdit(player, AssetLockType.FILM, filmId))
        {
            AssetLockManager.notifyLocked(server, player, AssetLockType.FILM);
        }
    }

    private CollabCommitReceivers()
    {}
}
