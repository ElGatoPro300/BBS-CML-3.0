package mchorse.bbs_mod.api.adapter;

import mchorse.bbs_mod.api.AddonCatalog;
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
import net.fabricmc.loader.api.metadata.ModMetadata;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.PrintWriter;
import java.io.StringWriter;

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
            ModMetadata metadata = container.getProvider().getMetadata();
            String id = metadata.getId();
            AddonCatalog.Token token = bus.getAddons().discover(new AddonCatalog.Metadata(id,
                metadata.getName(), metadata.getVersion().getFriendlyString(), metadata.getDescription(),
                metadata.getAuthors().stream().map(author -> author.getName()).toList()), side);
            Integer requiredApiVersion = null;

            try
            {
                BBSAddonMod addon = container.getEntrypoint();
                requiredApiVersion = addon.requiredApiVersion();
                BBSApi.requireVersion(id, requiredApiVersion);
                AddonContext context = new AddonContext(id, side, BBSApi.VERSION);
                addon.initialize(context);
                bus.register(addon);
                bus.register(new Shutdown(bus, addon, context, token, requiredApiVersion));
                bus.getAddons().update(token, AddonCatalog.State.LOADED, requiredApiVersion, "");
                LOGGER.info("Loaded BBS addon {} ({}, API {})", id, side, context.apiVersion());
            }
            catch (Throwable e)
            {
                AddonFailures.rethrowFatal(e);
                bus.getAddons().update(token, AddonCatalog.State.FAILED, requiredApiVersion, diagnostic(e));
                LOGGER.error("Failed to initialize BBS addon {} ({})", id, side, e);
            }
        }
    }

    private static String diagnostic(Throwable error)
    {
        StringWriter text = new StringWriter();
        error.printStackTrace(new PrintWriter(text));

        return text.toString();
    }

    private static final class Shutdown
    {
        private final EventBus bus;
        private final BBSAddonMod addon;
        private final AddonContext context;
        private final AddonCatalog.Token token;
        private final int requiredApiVersion;
        private boolean closed;

        private Shutdown(EventBus bus, BBSAddonMod addon, AddonContext context, AddonCatalog.Token token, int requiredApiVersion)
        {
            this.bus = bus;
            this.addon = addon;
            this.context = context;
            this.token = token;
            this.requiredApiVersion = requiredApiVersion;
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
                this.bus.getAddons().update(this.token, AddonCatalog.State.STOPPED, this.requiredApiVersion, "");
            }
            catch (Throwable error)
            {
                AddonFailures.rethrowFatal(error);
                this.bus.getAddons().update(this.token, AddonCatalog.State.FAILED, this.requiredApiVersion, diagnostic(error));
                throw error;
            }
            finally
            {
                this.bus.unregister(this.addon);
                this.bus.unregister(this);
            }
        }
    }
}
