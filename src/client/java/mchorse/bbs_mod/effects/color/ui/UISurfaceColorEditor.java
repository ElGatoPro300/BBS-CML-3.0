package mchorse.bbs_mod.effects.color.ui;

import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.function.Consumer;

/** Reusable paint/emission controls for model forms, bodyparts and keyframes. */
public final class UISurfaceColorEditor extends UIElement
{
    private final UIColor color;
    private final UITrackpad intensity;
    private final UIColorMaskEditor mask;
    private final UITrackpad radius;
    private final Consumer<SurfaceColor> callback;

    public UISurfaceColorEditor(boolean glow, Consumer<SurfaceColor> callback)
    {
        this.callback = callback;
        this.color = new UIColor(value -> this.changed());
        this.intensity = new UITrackpad(value -> this.changed()).limit(-1D, glow ? Float.MAX_VALUE : 1D).values(0.01D, 0.001D, 0.1D);
        this.radius = new UITrackpad(value -> this.changed()).limit(0D, 128D).values(1D, 0.1D, 10D);
        this.mask = new UIColorMaskEditor(value -> this.changed());
        this.column(5).vertical().stretch().height(0);
        this.add(this.color, UI.labelRow(UIKeys.MODEL_COLOR_INTENSITY, this.intensity));
        if (glow)
        {
            this.add(UI.labelRow(UIKeys.MODEL_GLOW_RADIUS, this.radius));
        }
        this.add(this.mask);
        this.setValue(SurfaceColor.DISABLED);
    }

    public void setValue(SurfaceColor value)
    {
        this.color.setColor(new Color(value.red(), value.green(), value.blue(), 1F).getARGBColor());
        this.intensity.setValue(value.intensity());
        this.mask.setValue(value.mask());
        this.radius.setValue(value.radius());
    }

    public SurfaceColor getValue()
    {
        Color value = this.color.picker.color;

        return new SurfaceColor(value.r, value.g, value.b, (float) this.intensity.getValue(), this.mask.getValue(), (float) this.radius.getValue());
    }

    private void changed()
    {
        this.callback.accept(this.getValue());
    }
}
