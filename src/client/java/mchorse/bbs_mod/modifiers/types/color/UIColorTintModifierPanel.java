package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Inspector of {@link ColorTintModifier}: the colour, how strongly it applies and how it combines with the surface. */
public class UIColorTintModifierPanel extends UIColorModifierPanel<ColorTintModifier>
{
    public final UIColor tint;
    public final UITrackpad strength;
    public final UIModifierChoiceStrip mode;

    public UIColorTintModifierPanel()
    {
        super(ColorTintModifier.class);

        this.tint = this.rgbPicker();
        this.strength = this.floatTrackpad("strength", (m, v) -> m.strength.set(v));
        this.strength.limit(0D, 1D);
        this.mode = new UIModifierChoiceStrip((b) ->
        {
            if (this.color != null)
            {
                this.color.mode.set(ColorPassPlan.TintMode.values()[b.getValue()].id);
            }
        });
        this.mode.option(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_MULTIPLY);
        this.mode.option(Icons.ADD, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_ADD);
        this.mode.option(Icons.EXCHANGE, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_REPLACE);

        /* A tip on every option */
        this.tint.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.tint"));
        this.strength.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.tint_strength"));
        this.mode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.mode"));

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

        this.fillRgb(this.tint, this.color.colorR.get(), this.color.colorG.get(), this.color.colorB.get());

        this.strength.setValue(this.read("strength", this.color.strength.get()));
        this.mode.setValue(ColorPassPlan.TintMode.fromId(this.color.mode.get()).ordinal());
    }

    @Override
    protected void storeRgb(ColorTintModifier modifier, float red, float green, float blue)
    {
        modifier.colorR.set(red);
        modifier.colorG.set(green);
        modifier.colorB.set(blue);
    }
}
