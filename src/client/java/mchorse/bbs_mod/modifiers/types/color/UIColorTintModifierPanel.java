package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

/** Inspector of {@link ColorTintModifier}: the colour, how strongly it applies and how it combines with the surface. */
public class UIColorTintModifierPanel extends UIColorModifierPanel<ColorTintModifier>
{
    public final UIColor tint;
    public final UITrackpad strength;
    public final UICirculate mode;

    private boolean suppressColorSync;

    public UIColorTintModifierPanel()
    {
        super(ColorTintModifier.class);

        this.tint = new UIColor((c) -> this.writeColor(c));
        this.tint.direction(Direction.LEFT);
        this.strength = this.floatTrackpad("strength", (m, v) -> m.strength.set(v));
        this.strength.limit(0D, 1D);
        this.mode = new UICirculate((b) ->
        {
            if (this.color != null)
            {
                this.color.mode.set(ColorPassPlan.TintMode.values()[b.getValue()].id);
            }
        });
        this.mode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_MULTIPLY);
        this.mode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_ADD);
        this.mode.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_REPLACE);

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "color.tint", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_TINT, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_COLOR, this.tint),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_STRENGTH, this.strength),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE, this.mode)
        ));
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.color == null)
        {
            return;
        }

        this.suppressColorSync = true;

        try
        {
            this.tint.setColor(
                channel(this.read("color_r", this.color.colorR.get())) << 16
                    | channel(this.read("color_g", this.color.colorG.get())) << 8
                    | channel(this.read("color_b", this.color.colorB.get()))
            );
        }
        finally
        {
            this.suppressColorSync = false;
        }

        this.strength.setValue(this.read("strength", this.color.strength.get()));
        this.mode.setValue(ColorPassPlan.TintMode.fromId(this.color.mode.get()).ordinal());
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    private void writeColor(int rgb)
    {
        if (this.suppressColorSync || this.color == null)
        {
            return;
        }

        float r = (rgb >> 16 & 255) / 255F;
        float g = (rgb >> 8 & 255) / 255F;
        float b = (rgb & 255) / 255F;

        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat("color_r", r);
            this.animatableSink.writeFloat("color_g", g);
            this.animatableSink.writeFloat("color_b", b);
        }
        else
        {
            this.color.colorR.set(r);
            this.color.colorG.set(g);
            this.color.colorB.set(b);
        }
    }
}
