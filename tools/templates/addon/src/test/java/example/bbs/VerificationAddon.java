package example.bbs;

import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.events.BBSReadyEvent;

/** Included only by bbs-tools build-addon-example --verify. */
public class VerificationAddon implements BBSAddonMod
{
    @Subscribe
    public void ready(BBSReadyEvent event)
    {
        AddonChecks.run();
    }
}
