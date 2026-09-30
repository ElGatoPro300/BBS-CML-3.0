package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Color;

/** Controls only; persistence belongs to ModelForm's Values. */
public class UIModelOutlineOptions extends UIElement
{
    private final UIToggle enabled;
    private final UIColor color;
    private final UITrackpad thickness;
    private final UIToggle rainbow;
    private final UITrackpad speed;
    private final UITrackpad scale;
    private ModelForm form;

    public UIModelOutlineOptions()
    {
        this.enabled = new UIToggle(UIKeys.MODEL_OUTLINE_ENABLED, b -> this.form.outline.set(b.getValue()));
        this.color = new UIColor(c -> this.form.outlineColor.set(new Color().set(c))).withAlpha();
        this.color.direction(Direction.LEFT);
        this.thickness = new UITrackpad(v -> this.form.outlineThickness.set(v.floatValue()));
        this.thickness.limit(0, 16);
        this.rainbow = new UIToggle(UIKeys.MODEL_OUTLINE_RAINBOW, b -> this.form.outlineRainbow.set(b.getValue()));
        this.speed = new UITrackpad(v -> this.form.outlineRainbowSpeed.set(v.floatValue()));
        this.speed.limit(0, 10);
        this.scale = new UITrackpad(v -> this.form.outlineRainbowScale.set(v.floatValue()));
        this.scale.limit(0.1, 10);

        this.column(5).vertical().stretch().height(0);
        this.add(this.enabled, UI.label(UIKeys.MODEL_OUTLINE_COLOR), this.color,
            UI.label(UIKeys.MODEL_OUTLINE_THICKNESS), this.thickness, this.rainbow,
            UI.label(UIKeys.MODEL_OUTLINE_SPEED), this.speed,
            UI.label(UIKeys.MODEL_OUTLINE_SCALE), this.scale);
    }

    public void setForm(ModelForm form)
    {
        this.form = form;
        this.enabled.setValue(form.outline.get());
        this.color.setColor(form.outlineColor.get().getARGBColor());
        this.thickness.setValue(form.outlineThickness.get());
        this.rainbow.setValue(form.outlineRainbow.get());
        this.speed.setValue(form.outlineRainbowSpeed.get());
        this.scale.setValue(form.outlineRainbowScale.get());
    }
}
