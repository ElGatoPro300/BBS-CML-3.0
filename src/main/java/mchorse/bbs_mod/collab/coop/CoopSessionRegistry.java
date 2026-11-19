package mchorse.bbs_mod.collab.coop;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure domain registry tracking active cooperative recording sessions, player membership,
 * and post-merge branch write grace locks.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CoopSessionRegistry
{
    private final Map<Long, CoopSession> sessions = new HashMap<>();
    private final Map<UUID, Long> membership = new HashMap<>();
    private final Map<String, Long> filmSessions = new HashMap<>();
    private final Map<String, Long> filmLocks = new ConcurrentHashMap<>();
    private long nextId = 1L;

    public synchronized boolean isPlayerInSession(UUID uuid)
    {
        return uuid != null && this.membership.containsKey(uuid);
    }

    public synchronized boolean isFilmSessionActive(String filmId)
    {
        return filmId != null && this.filmSessions.containsKey(filmId);
    }

    public boolean isFilmLockedForEditing(String filmId, String branch)
    {
        if (filmId == null || branch == null)
        {
            return false;
        }

        Long sessionId;

        synchronized (this)
        {
            sessionId = this.filmSessions.get(filmId);

            if (sessionId != null)
            {
                CoopSession session = this.sessions.get(sessionId);

                if (session != null && branch.equals(session.branch))
                {
                    return true;
                }
            }
        }

        Long expiry = this.filmLocks.get(lockKey(filmId, branch));

        return expiry != null && expiry.longValue() > System.currentTimeMillis();
    }

    public synchronized CoopSession create(String filmId, UUID hostId, String hostName, String branch, int replayCount, long deadline)
    {
        CoopSession session = new CoopSession(this.nextId++, filmId, hostId, branch, replayCount, deadline);

        session.members.put(hostId, new CoopSession.Member(hostId, hostName));
        this.sessions.put(session.id, session);
        this.filmSessions.put(filmId, session.id);
        this.membership.put(hostId, session.id);

        return session;
    }

    public synchronized void addInvited(CoopSession session, UUID playerId, String name)
    {
        session.invited.put(playerId, new CoopSession.Member(playerId, name));
        this.membership.put(playerId, session.id);
    }

    public synchronized CoopSession get(long sessionId)
    {
        return this.sessions.get(sessionId);
    }

    public synchronized CoopSession findForPlayer(UUID playerId)
    {
        Long sessionId = playerId == null ? null : this.membership.get(playerId);

        return sessionId == null ? null : this.sessions.get(sessionId);
    }

    public synchronized boolean isMemberInSession(UUID playerId, long sessionId)
    {
        return playerId != null && Long.valueOf(sessionId).equals(this.membership.get(playerId));
    }

    public synchronized void releaseMembership(UUID playerId)
    {
        if (playerId != null)
        {
            this.membership.remove(playerId);
        }
    }

    public synchronized void releaseMembership(UUID playerId, long sessionId)
    {
        if (playerId != null)
        {
            this.membership.remove(playerId, sessionId);
        }
    }

    public synchronized void removeSession(CoopSession session, long lockUntilMs)
    {
        this.sessions.remove(session.id);

        if (Long.valueOf(session.id).equals(this.filmSessions.get(session.filmId)))
        {
            this.filmSessions.remove(session.filmId);
        }

        if (session.branch != null)
        {
            this.filmLocks.put(lockKey(session.filmId, session.branch), Long.valueOf(lockUntilMs));
        }

        for (UUID uuid : session.collectAllParticipants())
        {
            this.membership.remove(uuid, session.id);
        }
    }

    public synchronized List<CoopSession> snapshotSessions()
    {
        return new ArrayList<>(this.sessions.values());
    }

    public void sweepExpiredLocks(long nowMs)
    {
        if (!this.filmLocks.isEmpty())
        {
            this.filmLocks.values().removeIf((expiry) -> expiry.longValue() <= nowMs);
        }
    }

    public synchronized void reset()
    {
        this.sessions.clear();
        this.membership.clear();
        this.filmSessions.clear();
        this.filmLocks.clear();
        this.nextId = 1L;
    }

    private static String lockKey(String filmId, String branch)
    {
        return filmId + '\t' + branch;
    }
}
