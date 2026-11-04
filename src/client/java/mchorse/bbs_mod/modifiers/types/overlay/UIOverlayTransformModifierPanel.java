package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformChannels;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.values.UIValues;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Inspector for {@link OverlayTransformModifier}: the five groups of the transform of a form in the grid of the transform editor,
 * written as keys when the panel sits in the timeline.
 */
public class UIOverlayTransformModifierPanel extends UIModifierPanel
{
    private final Map<String, UITrackpad> pads = new LinkedHashMap<>();
    private final UIOverlayTransformGrid transform;

    private OverlayTransformModifier overlay;

    public UIOverlayTransformModifierPanel()
    {
        this.transform = new UIOverlayTransformGrid(this::write);

        /* The trackpads of the grid, by the channel they write */
        UITrackpad[] pads = {
            this.transform.tx, this.transform.ty, this.transform.tz,
            this.transform.rx, this.transform.ry, this.transform.rz,
            this.transform.r2x, this.transform.r2y, this.transform.r2z,
            this.transform.sx, this.transform.sy, this.transform.sz,
            this.transform.px, this.transform.py, this.transform.pz
        };

        for (int i = 0; i < pads.length; i++)
        {
            String id = OverlayTransformChannels.ALL.get(i);
            UITrackpad pad = pads[i];

            UIValues.resettable(pad, () ->
                this.animatableSink != null || this.overlay == null ? null : this.overlay.channel(id), () ->
            {
                if (this.overlay != null)
                {
                    pad.setValue(this.read(id));
                }
            });
            this.wireAnimatableTrackpad(pad, id);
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
        this.addTypeControl(this.transform);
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
