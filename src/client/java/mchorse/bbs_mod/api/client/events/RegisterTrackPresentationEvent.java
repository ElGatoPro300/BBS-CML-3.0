package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;

/** Posted before any timeline is built. Use replace explicitly when overriding another descriptor. */
public record RegisterTrackPresentationEvent(TrackPresentationRegistry registry)
{
    public void register(TrackPresentation presentation)
    {
        this.registry.register(presentation);
    }
}
