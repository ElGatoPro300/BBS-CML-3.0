package mchorse.bbs_mod.modifiers.types.bevel;

import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.modifiers.bevel.BevelModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

/** Inspector for {@link BevelModifier}. */
public class UIBevelModifierPanel extends UIModifierPanel
{
    private final UITrackpad size;
    private final UITrackpad segments;

    private BevelModifier bevel;

    public UIBevelModifierPanel()
    {
        this.size = this.keyedFloat(BevelModifier.class, "size", (bevel, v) -> bevel.size.set(v)).limit(0D, BevelModifier.MAX_SIZE).increment(0.25D);
        this.size.tooltip(BevelLabels.tip("size"), Direction.BOTTOM);
        this.segments = new UITrackpad((v) ->
        {
            if (this.bevel != null)
            {
                this.bevel.segments.set(v.intValue());
            }
        }).limit(1D, ShapeSpec.MAX_SEGMENTS, true);
        this.segments.tooltip(BevelLabels.tip("segments"), Direction.BOTTOM);

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "bevel.bevel", UIKeys.C_MODIFIER_TYPE.get(BevelModifier.ID), true,
            UI.labelRow(BevelLabels.own("size"), this.size),
            UI.labelRow(BevelLabels.own("segments"), this.segments)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.bevel = modifier instanceof BevelModifier bevel ? bevel : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.bevel == null)
        {
            return;
        }

        this.size.setValue(this.animatableSink != null ? this.animatableSink.readFloat("size", this.bevel.size.get()) : this.bevel.size.get());
        this.segments.setValue(this.bevel.segments.get());
    }
}
