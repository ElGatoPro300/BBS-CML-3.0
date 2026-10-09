package mchorse.bbs_mod.effects.color.ui;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;

/** The same value editor is used by model properties and composite keyframes. */
public final class UIColorEffectsEditor extends UIElement
{
    private final UITrackpad brightness;
    private final UITrackpad contrast;
    private final UITrackpad hue;
    private final UITrackpad saturation;
    private final UIColorMaskEditor mask;
    private final UISurfaceColorEditor paint;
    private final UISurfaceColorEditor glow;
    private final Consumer<ColorEffects> callback;

    public UIColorEffectsEditor(Consumer<ColorEffects> callback)
    {
        this.callback = callback;
        this.brightness = new UITrackpad(v -> this.changed()).values(0.01D, 0.001D, 0.1D);
        this.contrast = new UITrackpad(v -> this.changed()).values(0.01D, 0.001D, 0.1D);
        this.hue = new UITrackpad(v -> this.changed()).limit(-ColorEffects.MAX_HUE, ColorEffects.MAX_HUE).values(1D, 0.1D, 10D);
        this.saturation = new UITrackpad(v -> this.changed()).values(0.01D, 0.001D, 0.1D);
        this.mask = new UIColorMaskEditor(v -> this.changed());
        this.paint = new UISurfaceColorEditor(false, v -> this.changed());
        this.glow = new UISurfaceColorEditor(true, v -> this.changed());

        this.column(5).vertical().stretch().height(0);
        this.add(
            UI.labelRow(UIKeys.MODEL_COLOR_EFFECTS_BRIGHTNESS, this.brightness),
            UI.labelRow(UIKeys.MODEL_COLOR_EFFECTS_CONTRAST, this.contrast),
            UI.labelRow(UIKeys.MODEL_COLOR_EFFECTS_HUE, this.hue),
            UI.labelRow(UIKeys.MODEL_COLOR_EFFECTS_SATURATION, this.saturation),
            this.mask,
            new UISection(UIKeys.MODEL_COLOR_PAINT, this.paint),
            new UISection(UIKeys.MODEL_COLOR_GLOW, this.glow),
            new UIButton(UIKeys.MODEL_COLOR_EFFECTS_RESET, b ->
            {
                this.setValue(ColorEffects.DEFAULT);
                this.changed();
            })
        );
        this.setValue(ColorEffects.DEFAULT);
    }

    public void setValue(ColorEffects value)
    {
        this.brightness.setValue(value.brightness());
        this.contrast.setValue(value.contrast());
        this.hue.setValue(value.hue());
        this.saturation.setValue(value.saturation());
        this.mask.setValue(value.mask());
        this.paint.setValue(value.paint());
        this.glow.setValue(value.glow());
    }

    private void changed()
    {
        this.callback.accept(new ColorEffects((float) this.brightness.getValue(), (float) this.contrast.getValue(),
            (float) this.hue.getValue(), (float) this.saturation.getValue(), this.mask.getValue(),
            this.paint.getValue(), this.glow.getValue()));
    }
}
