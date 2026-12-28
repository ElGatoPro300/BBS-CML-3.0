package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.commits.FilmBranchStore;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.network.CollabCommitNetwork;
import mchorse.bbs_mod.collab.network.CollabCoopNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side coordinator for cooperative recording sessions: validates invitations,
 * prepares invitee branch checkouts, drives the picking room, collects each participant's
 * recorded take, and merges all takes back into the session branch film.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CoopSessionManager
{
    private static final CoopSessionRegistry REGISTRY = new CoopSessionRegistry();

    private CoopSessionManager()
    {}

    private static long inviteDurationMs()
    {
        if (BBSSettings.coopInviteSeconds == null)
        {
            return 60_000L;
        }

        return Math.max(10, BBSSettings.coopInviteSeconds.get()) * 1000L;
    }

    public static boolean isPlayerInSession(UUID uuid)
    {
        return REGISTRY.isPlayerInSession(uuid);
    }

    public static boolean isFilmLockedForEditing(String filmId, String branch)
    {
        return REGISTRY.isFilmLockedForEditing(filmId, branch);
    }

    public static void invite(MinecraftServer server, ServerPlayerEntity host, String filmId, List<UUID> targets)
    {
        if (server == null || host == null)
        {
            return;
        }

        UUID hostId = host.getUuid();

        if (filmId == null || filmId.isEmpty() || REGISTRY.isPlayerInSession(hostId))
        {
            sendChat(host, "bbs.collab.coop.error.busy");

            return;
        }

        if (REGISTRY.isFilmSessionActive(filmId))
        {
            sendChat(host, "bbs.collab.coop.error.film_busy");

            return;
        }

        if (!BbsOpManager.isPanelAllowed(host))
        {
            sendChat(host, "bbs.collab.coop.error.no_record");

            return;
        }

        String branch = FilmBranchStore.playerBranch(filmId, hostId);
        Film film = CollabFilmBranchBridge.working(filmId, branch);

        if (film == null)
        {
            sendChat(host, "bbs.collab.coop.error.no_film");

            return;
        }

        int replayCount = film.replays.getList().size();

        /* The host claims a replay too, hence targets + 1 slots are required. */
        if (replayCount < targets.size() + 1)
        {
            sendChat(host, "bbs.collab.coop.error.not_enough_replays");

            return;
        }

        List<ServerPlayerEntity> targetPlayers = validateInviteTargets(server, host, hostId, targets);

        if (targetPlayers == null)
        {
            return;
        }

        long now = System.currentTimeMillis();
        String hostName = host.getGameProfile().getName();
        CoopSession session = REGISTRY.create(filmId, hostId, hostName, branch, replayCount, now + inviteDurationMs());

        for (ServerPlayerEntity player : targetPlayers)
        {
            REGISTRY.addInvited(session, player.getUuid(), player.getGameProfile().getName());
        }

        for (ServerPlayerEntity player : targetPlayers)
        {
            CollabCoopNetwork.sendRequest(player, session, hostName, session.deadline - now);
        }
    }

    private static List<ServerPlayerEntity> validateInviteTargets(MinecraftServer server, ServerPlayerEntity host, UUID hostId, List<UUID> targets)
    {
        Set<UUID> seen = new HashSet<>();
        List<ServerPlayerEntity> targetPlayers = new ArrayList<>();

        for (UUID target : targets)
        {
            if (target.equals(hostId) || !seen.add(target) || REGISTRY.isPlayerInSession(target))
            {
                sendChat(host, "bbs.collab.coop.error.busy");

                return null;
            }

            ServerPlayerEntity player = server.getPlayerManager().getPlayer(target);

            if (player == null)
            {
                sendChat(host, "bbs.collab.coop.error.offline");

                return null;
            }

            if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM) || !BbsOpManager.canEdit(player, BbsOpDomain.RECORD))
            {
                sendChat(host, "bbs.collab.coop.error.no_record");

                return null;
            }

            targetPlayers.add(player);
        }

        return targetPlayers;
    }

    public static void respond(MinecraftServer server, ServerPlayerEntity player, long sessionId, boolean accept, MapType incomingFilm, String sentBranch)
    {
        CoopSession session = REGISTRY.get(sessionId);
        UUID uuid = player.getUuid();

        if (session == null || !REGISTRY.isMemberInSession(uuid, sessionId) || session.isRecording())
        {
            return;
        }

        if (!accept)
        {
            session.invited.remove(uuid);
            REGISTRY.releaseMembership(uuid, sessionId);

            if (session.invited.isEmpty() && session.members.size() <= 1)
            {
                end(server, session, CoopSession.END_ALL_DENIED);
            }

            return;
        }

        if (System.currentTimeMillis() > session.deadline)
        {
            return;
        }

        CoopSession.Member invited = session.invited.remove(uuid);

        if (invited != null && !session.members.containsKey(uuid))
        {
            session.members.put(uuid, invited);
        }

        if (!CollabCommitNetwork.prepareCoopBranchSwitch(server, player, session.filmId, session.branch, incomingFilm, sentBranch))
        {
            handleBranchSwitchFailure(server, player, session, uuid);

            return;
        }

        session.phase = CoopSession.Phase.PICKING;
        broadcastRoom(server, session);
    }

    private static void handleBranchSwitchFailure(MinecraftServer server, ServerPlayerEntity player, CoopSession session, UUID uuid)
    {
        session.members.remove(uuid);
        session.invited.remove(uuid);
        REGISTRY.releaseMembership(uuid, session.id);
        sendChat(player, "bbs.collab.coop.error.branch_switch");

        ServerPlayerEntity hostPlayer = server.getPlayerManager().getPlayer(session.host);

        if (hostPlayer != null)
        {
            hostPlayer.sendMessage(Text.translatable("bbs.collab.coop.notify.player_branch_switch_failed", player.getGameProfile().getName()).formatted(Formatting.YELLOW), false);
        }

        if (session.invited.isEmpty() && session.members.size() <= 1)
        {
            end(server, session, CoopSession.END_BRANCH_SWITCH_FAILED);
        }
        else if (session.isPicking())
        {
            broadcastRoom(server, session);
        }
    }

    public static void pick(MinecraftServer server, ServerPlayerEntity player, long sessionId, int index)
    {
        CoopSession session = REGISTRY.get(sessionId);

        if (session != null && session.claimReplay(player.getUuid(), index))
        {
            broadcastRoom(server, session);
        }
    }

    public static void leave(MinecraftServer server, ServerPlayerEntity player, long sessionId)
    {
        CoopSession session = REGISTRY.get(sessionId);
        UUID uuid = player.getUuid();

        if (session == null || !REGISTRY.isMemberInSession(uuid, sessionId))
        {
            return;
        }

        removeParticipant(server, session, uuid);

        /* A client that could not start or keep its take may still have the room open */
        if (session.isRecording())
        {
            CollabCoopNetwork.sendEnd(player, session.id, CoopSession.END_HOST_DISBAND);
        }
    }

    private static void removeParticipant(MinecraftServer server, CoopSession session, UUID uuid)
    {
        /* Once everybody records nobody is needed to lead: the takes of the others are still merged */
        if (uuid.equals(session.host) && !session.isRecording())
        {
            end(server, session, CoopSession.END_HOST_LEFT);

            return;
        }

        session.invited.remove(uuid);
        session.pendingData.remove(uuid);
        session.members.remove(uuid);
        REGISTRY.releaseMembership(uuid, session.id);

        if (session.isRecording())
        {
            tryFinishRecording(server, session);
        }
        else if (session.phase == CoopSession.Phase.INVITING && session.invited.isEmpty())
        {
            /* Nobody is left to accept, and the host has no room open yet to close the session from */
            end(server, session, CoopSession.END_ALL_DENIED);
        }
        else
        {
            broadcastRoom(server, session);
        }
    }

    public static void start(MinecraftServer server, ServerPlayerEntity player, long sessionId)
    {
        CoopSession session = REGISTRY.get(sessionId);

        if (session == null || !player.getUuid().equals(session.host) || !session.isPicking() || !session.allMembersPicked())
        {
            return;
        }

        Film film = CollabFilmBranchBridge.working(session.filmId, session.branch);

        if (film == null || film.replays.getList().size() < session.replayCount)
        {
            end(server, session, CoopSession.END_HOST_DISBAND);

            return;
        }

        session.phase = CoopSession.Phase.RECORDING;
        session.recordingStartedAt = System.currentTimeMillis();
        session.pendingData.clear();
        session.pendingData.addAll(session.members.keySet());

        for (CoopSession.Member member : session.members.values())
        {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(member.uuid);

            if (p != null)
            {
                CollabCommitNetwork.sendBranchFilmTo(p, session.filmId, session.branch);
                CollabCoopNetwork.sendBegin(p, session.id, session.filmId, member.pick);
            }
        }

        broadcastRoom(server, session);
    }

    public static void hostCancel(MinecraftServer server, ServerPlayerEntity player, long sessionId)
    {
        CoopSession session = REGISTRY.get(sessionId);

        if (session == null || !player.getUuid().equals(session.host) || session.isRecording())
        {
            return;
        }

        end(server, session, CoopSession.END_HOST_DISBAND);
    }

    public static void relayMouse(MinecraftServer server, ServerPlayerEntity player, long sessionId, float nx, float ny)
    {
        CoopSession session = REGISTRY.get(sessionId);
        UUID uuid = player.getUuid();

        if (session == null || !session.members.containsKey(uuid) || nx < -0.1F || nx > 1.1F || ny < -0.1F || ny > 1.1F)
        {
            return;
        }

        for (UUID memberId : session.members.keySet())
        {
            if (memberId.equals(uuid))
            {
                continue;
            }

            ServerPlayerEntity p = server.getPlayerManager().getPlayer(memberId);

            if (p != null)
            {
                CollabCoopNetwork.sendMouse(p, sessionId, uuid, nx, ny);
            }
        }
    }

    /**
     * Keeps the actions that the server recorded of a player until their take arrives, which only has what the client recorded.
     *
     * @return false when the player is not recording a take of a session of this film
     */
    public static boolean keepRecordedActions(ServerPlayerEntity player, String filmId, int tick, Clips clips)
    {
        UUID uuid = player.getUuid();
        CoopSession session = REGISTRY.findForPlayer(uuid);

        if (session == null || !session.isRecording() || !session.pendingData.contains(uuid) || !session.filmId.equals(filmId))
        {
            return false;
        }

        session.recordedActions.put(uuid, new CoopSession.RecordedActions(tick, clips));

        return true;
    }

    public static boolean onRecordingFinished(MinecraftServer server, ServerPlayerEntity player, String filmId, int replayIndex, MapType replayData)
    {
        UUID uuid = player.getUuid();
        CoopSession session = REGISTRY.findForPlayer(uuid);

        if (session == null || !session.isRecording() || !session.pendingData.contains(uuid) || !session.filmId.equals(filmId))
        {
            return false;
        }

        CoopSession.Member member = session.members.get(uuid);
        int index = member != null && member.pick >= 0 ? member.pick : replayIndex;

        session.received.put(uuid, new CoopSession.MergedTake(index, replayData, session.recordedActions.remove(uuid)));
        session.pendingData.remove(uuid);
        session.members.remove(uuid);
        REGISTRY.releaseMembership(uuid, session.id);

        tryFinishRecording(server, session);

        return true;
    }

    private static void tryFinishRecording(MinecraftServer server, CoopSession session)
    {
        if (!session.pendingData.isEmpty())
        {
            return;
        }

        /* Everybody left without a take: there is nothing to merge */
        if (session.received.isEmpty())
        {
            end(server, session, CoopSession.END_HOST_DISBAND);

            return;
        }

        Film film = CollabFilmBranchBridge.working(session.filmId, session.branch);

        if (film != null)
        {
            List<Replay> replays = film.replays.getList();
            List<String> mergedNames = new ArrayList<>();
            int merged = 0;

            for (CoopSession.MergedTake take : session.received.values())
            {
                if (take.replayIndex < 0 || take.replayIndex >= replays.size())
                {
                    continue;
                }

                Replay replay = replays.get(take.replayIndex);

                CollabFilmServer.mergeReplayInto(replay, take.data);

                if (take.actions != null)
                {
                    replay.actions.copyOver(take.actions.clips, take.actions.tick);
                }

                mergedNames.add(session.filmId + "#" + take.replayIndex);
                merged++;
            }

            CollabFilmServer.commitCoopMerge(server, session.filmId, session.branch, film, session.collectRecordingParticipants());
            recordAuditLog(server, session, mergedNames, merged);
        }

        end(server, session, CoopSession.END_MERGED);
    }

    private static void recordAuditLog(MinecraftServer server, CoopSession session, List<String> mergedNames, int merged)
    {
        ServerPlayerEntity actor = server.getPlayerManager().getPlayer(session.host);

        if (actor == null && !session.received.isEmpty())
        {
            actor = server.getPlayerManager().getPlayer(session.received.keySet().iterator().next());
        }

        if (actor == null)
        {
            return;
        }

        Map<String, String> extra = new HashMap<>();

        extra.put("sessionId", String.valueOf(session.id));
        extra.put("host", nameOf(server, session.host));
        extra.put("members", String.valueOf(merged));

        for (Map.Entry<UUID, CoopSession.MergedTake> entry : session.received.entrySet())
        {
            extra.put("take:" + nameOf(server, entry.getKey()), String.valueOf(entry.getValue().replayIndex));
        }

        BehaviorLogManager.record(
            actor,
            BehaviorType.EDIT.id,
            BehaviorType.SUB_COOP_RECORDING,
            session.filmId,
            mergedNames.isEmpty() ? Collections.singletonList(session.filmId) : mergedNames,
            extra
        );
    }

    public static void onDisconnect(UUID uuid, MinecraftServer server)
    {
        CoopSession session = REGISTRY.findForPlayer(uuid);

        REGISTRY.releaseMembership(uuid);

        if (session != null)
        {
            removeParticipant(server, session, uuid);
        }
    }

    public static void sweep(MinecraftServer server)
    {
        long now = System.currentTimeMillis();

        REGISTRY.sweepExpiredLocks(now);

        for (CoopSession session : REGISTRY.snapshotSessions())
        {
            boolean pastDeadline = now > session.deadline;

            if (session.phase == CoopSession.Phase.INVITING && pastDeadline && !session.invited.isEmpty())
            {
                end(server, session, CoopSession.END_EXPIRED);
            }
            else if (session.isPicking() && pastDeadline && !session.invited.isEmpty())
            {
                for (UUID uuid : new ArrayList<>(session.invited.keySet()))
                {
                    session.invited.remove(uuid);
                    REGISTRY.releaseMembership(uuid, session.id);
                }
            }
            else if (session.isRecording() && now - session.recordingStartedAt > CoopSession.RECORDING_TIMEOUT_MS)
            {
                session.pendingData.clear();
                tryFinishRecording(server, session);
            }
        }
    }

    private static void end(MinecraftServer server, CoopSession session, int reason)
    {
        Set<UUID> participants = session.collectAllParticipants();

        REGISTRY.removeSession(session, System.currentTimeMillis() + CoopSession.FILM_LOCK_GRACE_MS);
        session.members.clear();
        session.invited.clear();

        for (UUID uuid : participants)
        {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);

            if (p != null)
            {
                CollabCoopNetwork.sendEnd(p, session.id, reason);
            }
        }
    }

    private static void broadcastRoom(MinecraftServer server, CoopSession session)
    {
        Film film = CollabFilmBranchBridge.working(session.filmId, session.branch);
        List<String> labels = new ArrayList<>();

        if (film != null)
        {
            for (Replay replay : film.replays.getList())
            {
                String label = replay.label.get();

                labels.add(label == null ? "" : label);
            }
        }

        for (UUID uuid : session.members.keySet())
        {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);

            if (p != null)
            {
                CollabCoopNetwork.sendRoom(p, session, labels);
            }
        }
    }

    private static String nameOf(MinecraftServer server, UUID uuid)
    {
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);

        return player != null ? player.getGameProfile().getName() : uuid.toString();
    }

    private static void sendChat(ServerPlayerEntity player, String langKey)
    {
        player.sendMessage(Text.translatable(langKey), false);
    }

    public static void reset()
    {
        REGISTRY.reset();
    }
}
