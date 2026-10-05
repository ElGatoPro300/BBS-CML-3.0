package example.bbs;

import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.RegisterClipPanelsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormPanelsEvent;
import mchorse.bbs_mod.api.client.events.RegisterFormSectionsEvent;
import mchorse.bbs_mod.api.client.events.RegisterL10nEvent;
import mchorse.bbs_mod.api.client.events.RegisterTrackPresentationEvent;
import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.forms.editors.forms.UIModelForm;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public class ExampleClientAddon implements BBSAddonMod
{
    @Override
    public int requiredApiVersion()
    {
        return 2;
    }

    @Subscribe
    public void languages(RegisterL10nEvent event)
    {
        event.l10n.registerOne(language -> Link.create("bbs_example:strings/" + language + ".json"));
    }

    @Subscribe
    public void sections(RegisterFormSectionsEvent event)
    {
        event.register(ExampleSection::new);
    }

    @Subscribe
    public void panels(RegisterFormPanelsEvent event)
    {
        event.register(editor ->
        {
            if (editor instanceof UIModelForm modelEditor)
            {
                modelEditor.registerPanel(new ExampleFormPanel(modelEditor), L10n.lang("bbs_example.group"), Icons.GEAR);
            }
        });
    }

    @Subscribe
    public void clipPanels(RegisterClipPanelsEvent event)
    {
        event.register(ExampleClip.class, ExampleClipPanel::new);
    }

    @Subscribe
    public void tracks(RegisterTrackPresentationEvent event)
    {
        event.register(new TrackPresentation("bbs_example:signal", "bbs_example.signal", 0x51d4c6,
            "bbs_example:controls", "bbs_example.group", "", 0));
        event.register(new TrackPresentation("bbs_example:detail", "bbs_example.detail", 0x76aaf0,
            "bbs_example:controls", "bbs_example.group", "bbs_example:signal", 1));
        event.register(new TrackPresentation("bbs_example:strength", "bbs_example.strength", 0xe9a15e,
            "bbs_example:properties", "bbs_example.group", "", 0));
        event.register(new TrackPresentation("bbs_example:strength_detail", "bbs_example.detail", 0x76aaf0,
            "bbs_example:properties", "bbs_example.group", "bbs_example:strength", 1));
        event.register(new TrackPresentation("bbs_example:amount", "bbs_example.amount", 0xb68ef0,
            "bbs_example:clip", "bbs_example.group", "", 0));
    }
}
