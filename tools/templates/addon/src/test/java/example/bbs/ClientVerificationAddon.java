package example.bbs;

import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

public class ClientVerificationAddon implements BBSAddonMod
{
    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.execute(ClientChecks::run));
    }
}
