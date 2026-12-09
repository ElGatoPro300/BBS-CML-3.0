package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.api.multiplayer.SessionMode;

/**
 * Posted on {@code BBSMod.events} whenever the client's multiplayer session mode
 * changes (world join, BBS server handshake received, or disconnect).
 */
public final class ClientSessionChangedEvent
{
    private final SessionMode mode;
    private final String serverKey;

    public ClientSessionChangedEvent(SessionMode mode, String serverKey)
    {
        this.mode = mode;
        this.serverKey = serverKey;
    }

    public SessionMode getMode()
    {
        return this.mode;
    }

    /**
     * Sanitized storage key for the current server, or empty string when not in a remote
     * vanilla server session.
     */
    public String getServerKey()
    {
        return this.serverKey;
    }
}
