package mchorse.bbs_mod.api.adapter;

import mchorse.bbs_mod.api.AddonContext;
import mchorse.bbs_mod.api.AddonFailures;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.BBSApi;
import mchorse.bbs_mod.api.EventBus;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.events.AddonShutdownEvent;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Fabric adapter; failures are identified by mod ID without stopping unrelated addons. */
public final class AddonLoader
{
    private static final Logger LOGGER = LoggerFactory.getLogger(AddonLoader.class);

    public static void validatePresentations(TrackPresentationRegistry registry)
    {
        registry.freezeValid().forEach((id, reason) -> LOGGER.error("Rejected addon track presentation {}: {}", id, reason));
    }

    public static void load(EventBus bus, String key, AddonContext.Side side)
    {
        for (EntrypointContainer<BBSAddonMod> container : FabricLoader.getInstance().getEntrypointContainers(key, BBSAddonMod.class))
        {
            String id = container.getProvider().getMetadata().getId();

            try
            {
                BBSAddonMod addon = container.getEntrypoint();
                BBSApi.requireVersion(id, addon.requiredApiVersion());
                AddonContext context = new AddonContext(id, side, BBSApi.VERSION);
                addon.initialize(context);
                bus.register(addon);
                bus.register(new Shutdown(bus, addon, context));
                LOGGER.info("Loaded BBS addon {} ({}, API {})", id, side, context.apiVersion());
            }
            catch (Throwable e)
            {
                AddonFailures.rethrowFatal(e);
                LOGGER.error("Failed to initialize BBS addon {} ({})", id, side, e);
            }
        }
    }

    private static final class Shutdown
    {
        private final EventBus bus;
        private final BBSAddonMod addon;
        private final AddonContext context;
        private boolean closed;

        private Shutdown(EventBus bus, BBSAddonMod addon, AddonContext context)
        {
            this.bus = bus;
            this.addon = addon;
            this.context = context;
        }

        @Subscribe(priority = Integer.MIN_VALUE)
        private void close(AddonShutdownEvent event)
        {
            if (this.closed)
            {
                return;
            }

            this.closed = true;

            try
            {
                this.addon.shutdown(this.context);
            }
            finally
            {
                this.bus.unregister(this.addon);
                this.bus.unregister(this);
            }
        }
    }
}
