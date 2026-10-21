package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.cubic.physics.WindControl;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

/** Shared wind controls; the owner applies edits through its value or keyframe notifications. */
public class UIWindControlEditor extends UIElement
{
    private final Consumer<Consumer<WindControl>> edit;
    private final UITrackpad strength;
    private final UITrackpad x;
    private final UITrackpad y;
    private final UITrackpad z;
    private final UITrackpad turbulence;
    private final UITrackpad turbulenceSpeed;
    private final UITrackpad turbulenceScale;
    private final UIToggle local;
    private boolean syncing;

    private static UITrackpad axis(Consumer<Double> callback, int color)
    {
        UITrackpad trackpad = new UITrackpad(callback).onlyNumbers().values(0.1D, 0.5D, 1D).increment(0.1D);

        trackpad.textbox.setColor(color);

        return trackpad;
    }

    public UIWindControlEditor(Consumer<Consumer<WindControl>> edit)
    {
        this.edit = edit;
        this.strength = new UITrackpad((v) -> this.edit((wind) -> wind.strength = v.floatValue()));
        this.strength.onlyNumbers().values(0.1D, 0.01D, 0.5D).increment(0.25D).limit(0D, 10D);
        this.strength.tooltip(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_STRENGTH);
        this.x = axis((v) -> this.edit((wind) -> wind.x = v.floatValue()), Colors.RED);
        this.y = axis((v) -> this.edit((wind) -> wind.y = v.floatValue()), Colors.GREEN);
        this.z = axis((v) -> this.edit((wind) -> wind.z = v.floatValue()), Colors.BLUE);
        this.x.tooltip(UIKeys.GENERAL_X);
        this.y.tooltip(UIKeys.GENERAL_Y);
        this.z.tooltip(UIKeys.GENERAL_Z);
        this.turbulence = new UITrackpad((v) -> this.edit((wind) -> wind.turbulence = v.floatValue()));
        this.turbulence.limit(0D, 1D).values(0.05D, 0.01D, 0.2D);
        this.turbulence.tooltip(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_TURBULENCE);
        this.turbulenceSpeed = new UITrackpad((v) -> this.edit((wind) -> wind.turbulenceSpeed = v.floatValue()));
        this.turbulenceSpeed.onlyNumbers().values(0.1D, 0.05D, 0.5D).increment(0.1D).limit(0D, 10D);
        this.turbulenceSpeed.tooltip(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_TURBULENCE_SPEED);
        this.turbulenceScale = new UITrackpad((v) -> this.edit((wind) -> wind.turbulenceScale = v.floatValue()));
        this.turbulenceScale.onlyNumbers().values(0.1D, 0.05D, 0.5D).increment(0.1D).limit(0D, 10D);
        this.turbulenceScale.tooltip(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_TURBULENCE_SCALE);
        this.local = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_LOCAL,
            (button) -> this.edit((wind) -> wind.local = button.getValue()));
        this.local.tooltip(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_LOCAL_TOOLTIP);

        this.column().vertical().stretch();
        this.add(
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_STRENGTH, this.strength),
            UI.label(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_DIRECTION),
            UI.row(this.x, this.y, this.z),
            this.local,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_TURBULENCE, this.turbulence),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_TURBULENCE_SPEED, this.turbulenceSpeed),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_WIND_TURBULENCE_SCALE, this.turbulenceScale)
        );
    }

    @Override
    public void setEnabled(boolean enabled)
    {
        super.setEnabled(enabled);
        this.strength.setEnabled(enabled);
        this.x.setEnabled(enabled);
        this.y.setEnabled(enabled);
        this.z.setEnabled(enabled);
        this.turbulence.setEnabled(enabled);
        this.turbulenceSpeed.setEnabled(enabled);
        this.turbulenceScale.setEnabled(enabled);
        this.local.setEnabled(enabled);
    }

    public void setWind(WindControl wind)
    {
        this.syncing = true;

        try
        {
            this.strength.setValue(wind.strength);
            this.x.setValue(wind.x);
            this.y.setValue(wind.y);
            this.z.setValue(wind.z);
            this.turbulence.setValue(wind.turbulence);
            this.turbulenceSpeed.setValue(wind.turbulenceSpeed);
            this.turbulenceScale.setValue(wind.turbulenceScale);
            this.local.setValue(wind.local);
        }
        finally
        {
            this.syncing = false;
        }
    }

    private void edit(Consumer<WindControl> mutation)
    {
        if (!this.syncing)
        {
            this.edit.accept(mutation);
        }
    }
}
