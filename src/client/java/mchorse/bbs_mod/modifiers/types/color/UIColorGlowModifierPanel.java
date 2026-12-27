package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.modifiers.color.ColorGlowModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

/** Inspector of {@link ColorGlowModifier}: the colour, the intensity (a negative value darkens) and the radius of the halo. */
public class UIColorGlowModifierPanel extends UIColorModifierPanel<ColorGlowModifier>
{
    public final UIColor glow;
    public final UITrackpad intensity;
    public final UITrackpad radius;
    public final UITrackpad colorMix;
    public final UIToggle haloOnly;

    private boolean suppressColorMix;

    public UIColorGlowModifierPanel()
    {
        super(ColorGlowModifier.class);

        this.glow = this.rgbPicker();
        this.intensity = this.floatTrackpad("intensity", (m, v) -> m.intensity.set(v));
        this.intensity.limit(-1D, 65504D);
        this.radius = this.floatTrackpad("radius", (m, v) -> m.radius.set(v));
        this.radius.limit(0D, 128D);

        /* Stored on the modifier, not keyed: how much of the color is drawn flat instead of multiplying the colors of the form */
        this.colorMix = new UITrackpad((v) ->
        {
            if (this.color != null && !this.suppressColorMix)
            {
                this.color.colorMix.set(v.floatValue());
            }
        });
        this.colorMix.limit(0D, 1D);
        this.colorMix.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.glow_mix"));

        this.haloOnly = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_HALO_ONLY, false, (b) ->
        {
            if (this.color != null)
            {
                this.color.haloOnly.set(b.getValue());
            }
        });
        this.haloOnly.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.glow_halo_only"));

        /* A tip on every option */
        this.glow.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.glow"));
        this.intensity.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.glow_intensity"));
        this.radius.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.glow_radius"));

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "color.glow", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_GLOW, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_COLOR, this.glow),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MIX, this.colorMix),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_INTENSITY, this.intensity),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_RADIUS, this.radius),
            this.haloOnly
        ));
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.color == null)
        {
            return;
        }

        this.suppressColorMix = true;

        try
        {
            this.colorMix.setValue(this.color.colorMix.get());
        }
        finally
        {
            this.suppressColorMix = false;
        }

        this.haloOnly.setValue(this.color.haloOnly.get());
        this.fillRgb(this.glow, this.color.colorR.get(), this.color.colorG.get(), this.color.colorB.get());
        this.intensity.setValue(this.read("intensity", this.color.intensity.get()));
        this.radius.setValue(this.read("radius", this.color.radius.get()));
    }

    @Override
    protected void storeRgb(ColorGlowModifier modifier, float red, float green, float blue)
    {
        modifier.colorR.set(red);
        modifier.colorG.set(green);
        modifier.colorB.set(blue);
    }
}
