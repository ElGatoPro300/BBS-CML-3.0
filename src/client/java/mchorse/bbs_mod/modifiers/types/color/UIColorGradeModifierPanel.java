package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

/** Inspector of {@link ColorGradeModifier}: brightness, contrast, hue and saturation. */
public class UIColorGradeModifierPanel extends UIColorModifierPanel<ColorGradeModifier>
{
    public final UITrackpad brightness;
    public final UITrackpad contrast;
    public final UITrackpad hue;
    public final UITrackpad saturation;

    public UIColorGradeModifierPanel()
    {
        super(ColorGradeModifier.class);

        this.brightness = this.floatTrackpad("brightness", (m, v) -> m.brightness.set(v));
        this.contrast = this.floatTrackpad("contrast", (m, v) -> m.contrast.set(v));
        this.hue = this.floatTrackpad("hue", (m, v) -> m.hue.set(v));
        this.hue.limit(-3600D, 3600D);
        this.saturation = this.floatTrackpad("saturation", (m, v) -> m.saturation.set(v));

        /* A tip on every option */
        this.brightness.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.brightness"));
        this.contrast.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.contrast"));
        this.hue.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.hue"));
        this.saturation.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.saturation"));

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "color.grade", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_GRADE, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_BRIGHTNESS, this.brightness),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_CONTRAST, this.contrast),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_HUE, this.hue),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_SATURATION, this.saturation)
        ));
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.color == null)
        {
            return;
        }

        this.brightness.setValue(this.read("brightness", this.color.brightness.get()));
        this.contrast.setValue(this.read("contrast", this.color.contrast.get()));
        this.hue.setValue(this.read("hue", this.color.hue.get()));
        this.saturation.setValue(this.read("saturation", this.color.saturation.get()));
    }
}
