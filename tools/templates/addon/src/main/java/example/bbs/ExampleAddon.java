package example.bbs;

import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.FormPropertyAliases;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.events.RegisterCameraClipsEvent;
import mchorse.bbs_mod.api.events.RegisterFormsEvent;
import mchorse.bbs_mod.api.events.RegisterReplayTracksEvent;
import mchorse.bbs_mod.api.events.RegisterSourcePacksEvent;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public class ExampleAddon implements BBSAddonMod
{
    @Override
    public int requiredApiVersion()
    {
        return 2;
    }

    @Subscribe
    public void forms(RegisterFormsEvent event)
    {
        event.register(Link.create("bbs_example:model"), ExampleForm.class);
        FormPropertyAliases.register("example_strength", "bbs_example:strength");
    }

    @Subscribe
    public void resources(RegisterSourcePacksEvent event)
    {
        event.registerAddon("bbs_example", ExampleAddon.class);
    }

    @Subscribe
    public void clips(RegisterCameraClipsEvent event)
    {
        event.factory.register(Link.create("bbs_example:lift"), ExampleClip.class, new ClipFactoryData(Icons.VERTICAL_ARROW, 0x51d4c6));
    }

    @Subscribe
    public void tracks(RegisterReplayTracksEvent event)
    {
        event.register(new ReplayTrack<>("bbs_example:signal", KeyframeFactories.FLOAT, ReplayTrack.Category.ACTIONS, "actions"),
            context -> context.entity().getExtraVariables()[9],
            (context, value) -> context.entity().getExtraVariables()[9] = value);
        event.register(new ReplayTrack<>("bbs_example:detail", KeyframeFactories.FLOAT, ReplayTrack.Category.ACTIONS, "actions"),
            null, null);
    }
}
