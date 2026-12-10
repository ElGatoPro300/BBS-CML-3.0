package mchorse.bbs_mod.api.multiplayer;

import mchorse.bbs_mod.forms.forms.Form;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe registry of active {@link MorphTransport} extensions.
 */
public final class MorphTransportRegistry
{
    private final List<MorphTransport> transports = new CopyOnWriteArrayList<>();

    public void register(MorphTransport transport)
    {
        if (transport != null && !this.transports.contains(transport))
        {
            this.transports.add(transport);
        }
    }

    public void unregister(MorphTransport transport)
    {
        if (transport != null)
        {
            this.transports.remove(transport);
        }
    }

    public List<MorphTransport> getAll()
    {
        return Collections.unmodifiableList(this.transports);
    }

    public void notifyMorphChanged(UUID playerId, Form form)
    {
        for (MorphTransport transport : this.transports)
        {
            try
            {
                transport.onLocalMorphChanged(playerId, form);
            }
            catch (Throwable t)
            {
                System.err.println("[BBS] MorphTransport failed in onLocalMorphChanged: " + t.getMessage());
            }
        }
    }

    public void notifyFormTrigger(UUID playerId, String triggerId, int type)
    {
        for (MorphTransport transport : this.transports)
        {
            try
            {
                transport.onLocalFormTrigger(playerId, triggerId, type);
            }
            catch (Throwable t)
            {
                System.err.println("[BBS] MorphTransport failed in onLocalFormTrigger: " + t.getMessage());
            }
        }
    }
}
