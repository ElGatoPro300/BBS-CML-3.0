package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.modifiers.color.ColorPaintModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

/** Inspector of {@link ColorPaintModifier}: the colour, how much of it replaces the surface and whether it ignores lighting. */
public class UIColorPaintModifierPanel extends UIColorModifierPanel<ColorPaintModifier>
{
    public final UIColor paint;
    public final UITrackpad intensity;
    public final UIToggle luminous;

    public UIColorPaintModifierPanel()
    {
        super(ColorPaintModifier.class);

        this.paint = this.rgbPicker();
        this.intensity = this.floatTrackpad("intensity", (m, v) -> m.intensity.set(v));
        this.intensity.limit(-1D, 1D);
        this.luminous = this.boolToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_LUMINOUS, "luminous", (m, v) -> m.luminous.set(v));

        /* A tip on every option */
        this.paint.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.paint"));
        this.intensity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.paint_intensity"));
        this.luminous.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.luminous"));

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "color.paint", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_PAINT, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_COLOR, this.paint),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_INTENSITY, this.intensity),
            this.luminous
        ));
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.color == null)
        {
            return;
        }

        this.fillRgb(this.paint, this.color.colorR.get(), this.color.colorG.get(), this.color.colorB.get());
        this.intensity.setValue(this.read("intensity", this.color.intensity.get()));
        this.luminous.setValue(this.readFlag("luminous", this.color.luminous.get()));
    }

    @Override
    protected void storeRgb(ColorPaintModifier modifier, float red, float green, float blue)
    {
        modifier.colorR.set(red);
        modifier.colorG.set(green);
        modifier.colorB.set(blue);
    }
}
