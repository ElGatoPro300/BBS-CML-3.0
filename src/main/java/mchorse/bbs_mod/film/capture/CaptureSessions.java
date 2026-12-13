package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The sessions of a take and the lookup entity id to replay index, kept in step with each other. */
public final class CaptureSessions
{
    private final List<CaptureSession> sessions = new ArrayList<>();
    private final Set<Integer> capturedIds = new HashSet<>();
    private final Map<Integer, Integer> replayIndices = new HashMap<>();

    public boolean isEmpty()
    {
        return this.sessions.isEmpty();
    }

    public List<CaptureSession> list()
    {
        return this.sessions;
    }

    public List<CaptureSession> view()
    {
        return Collections.unmodifiableList(this.sessions);
    }

    public boolean isCaptured(int entityId)
    {
        return this.capturedIds.contains(entityId);
    }

    public Set<Integer> capturedIds()
    {
        return Collections.unmodifiableSet(this.capturedIds);
    }

    /** The replay of an entity, or -1 when it is not captured. */
    public int replayIndexFor(int entityId)
    {
        Integer index = this.replayIndices.get(entityId);

        return index == null ? -1 : index;
    }

    public CaptureSession find(int entityId)
    {
        for (CaptureSession session : this.sessions)
        {
            if (session.entityId == entityId)
            {
                return session;
            }
        }

        return null;
    }

    public void add(CaptureSession session)
    {
        this.sessions.add(session);
        this.remember(session.entityId, session.replayIndex);
    }

    /** Stops tracking the entity but keeps the session (a player that waits for the respawn). */
    public void forget(int entityId)
    {
        this.capturedIds.remove(entityId);
        this.replayIndices.remove(entityId);
    }

    public void remove(CaptureSession session)
    {
        this.sessions.remove(session);
        this.forget(session.entityId);
    }

    /** A respawned player has another entity id: the same session follows it. */
    public void rebind(CaptureSession session, int newEntityId)
    {
        this.forget(session.entityId);

        session.entityId = newEntityId;

        this.remember(newEntityId, session.replayIndex);
    }

    public void clear()
    {
        this.sessions.clear();
        this.capturedIds.clear();
        this.replayIndices.clear();
    }

    private void remember(int entityId, int replayIndex)
    {
        this.capturedIds.add(entityId);
        this.replayIndices.put(entityId, replayIndex);
    }
}
