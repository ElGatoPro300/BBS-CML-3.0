package example.bbs;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

public class ExampleClipPanel extends UIClip<ExampleClip>
{
    public ExampleClipPanel(ExampleClip clip, IUIClipsDelegate delegate)
    {
        super(clip, delegate);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        UITrackpad amount = new UITrackpad(value -> this.editor.editMultiple(this.clip.amount, property -> property.set(value.floatValue())));
        amount.setValue(this.clip.amount.get());
        this.panels.add(new UISection(L10n.lang("bbs_example.amount"), amount));
    }
}
