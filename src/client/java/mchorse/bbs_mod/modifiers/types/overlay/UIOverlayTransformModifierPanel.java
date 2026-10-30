package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformChannels;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformVariables;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.values.UIValues;
import mchorse.bbs_mod.utils.Direction;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Inspector for {@link OverlayTransformModifier}: the five groups of the transform of a form, one row per axis, written as
 * keys when the panel sits in the timeline.
 */
public class UIOverlayTransformModifierPanel extends UIModifierPanel
{
    private final Map<String, UITrackpad> pads = new LinkedHashMap<>();

    private OverlayTransformModifier overlay;

    public UIOverlayTransformModifierPanel()
    {
        IKey description = L10n.lang(OverlayTransformVariables.DESCRIPTION);

        for (String id : OverlayTransformChannels.ALL)
        {
            UITrackpad pad = new UITrackpad((v) -> this.write(id, v.floatValue()));

            pad.tooltip(description, Direction.BOTTOM);
            UIValues.resettable(pad, () ->
                this.animatableSink != null || this.overlay == null ? null : this.overlay.channel(id), () ->
            {
                if (this.overlay != null)
                {
                    pad.setValue(this.read(id));
                }
            });
            this.wireAnimatableTrackpad(pad);
            this.pads.put(id, pad);
        }

        this.mountLayout();
    }

    /** The Limb scope of this type lists the base transform of each form and body part, not their bones. */
    @Override
    protected boolean listsBones()
    {
        return false;
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(this.section("translate", UIKeys.TRANSFORMS_TRANSLATE, OverlayTransformChannels.TRANSLATE));
        this.addTypeControl(this.section("rotate", UIKeys.TRANSFORMS_ROTATE, OverlayTransformChannels.ROTATE));
        this.addTypeControl(this.section("rotate2", UIKeys.TRANSFORMS_ROTATE2, OverlayTransformChannels.ROTATE2));
        this.addTypeControl(this.section("scale", UIKeys.TRANSFORMS_SCALE, OverlayTransformChannels.SCALE));
        this.addTypeControl(this.section("pivot", UIKeys.TRANSFORMS_PIVOT, OverlayTransformChannels.PIVOT));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.overlay = modifier instanceof OverlayTransformModifier ? (OverlayTransformModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.overlay == null)
        {
            return;
        }

        for (Map.Entry<String, UITrackpad> entry : this.pads.entrySet())
        {
            entry.getValue().setValue(this.read(entry.getKey()));
        }
    }

    /** One foldable group with a labelled row per axis; the label is the name of the channel, like its track. */
    private UIElement section(String name, IKey title, List<String> ids)
    {
        UIElement[] rows = new UIElement[ids.size()];

        for (int i = 0; i < rows.length; i++)
        {
            String id = ids.get(i);

            rows[i] = UI.labelRow(L10n.lang(OverlayTransformVariables.channelNameKey(id)), this.pads.get(id));
        }

        return UIModifierSections.section("overlay_transform." + name, title, true, rows);
    }

    private void write(String id, float value)
    {
        if (this.overlay == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(id, value);
        }
        else
        {
            this.overlay.channel(id).set(value);
        }
    }

    private float read(String id)
    {
        float stored = this.overlay.channel(id).get();

        return this.animatableSink != null ? this.animatableSink.readFloat(id, stored) : stored;
    }
}
