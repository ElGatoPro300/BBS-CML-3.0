package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.api.multiplayer.MorphTransport;
import mchorse.bbs_mod.api.multiplayer.MorphTransportRegistry;

/**
 * Posted on {@code BBSMod.events} during client startup so addons can register
 * external {@link MorphTransport} implementations (for example, friend-to-friend morph relays
 * on servers without BBS).
 */
public final class RegisterMorphTransportsEvent
{
    private final MorphTransportRegistry registry;

    public RegisterMorphTransportsEvent(MorphTransportRegistry registry)
    {
        this.registry = registry;
    }

    public void register(MorphTransport transport)
    {
        this.registry.register(transport);
    }

    public MorphTransportRegistry getRegistry()
    {
        return this.registry;
    }
}
