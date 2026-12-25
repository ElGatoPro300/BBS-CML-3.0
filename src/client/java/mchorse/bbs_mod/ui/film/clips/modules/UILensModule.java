package mchorse.bbs_mod.ui.film.clips.modules;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Edits a field of view as the focal length of a real lens. Only the field of view is ever stored. */
public class UILensModule extends UIElement
{
    private static final float[] LENSES = {14F, 18F, 24F, 35F, 50F, 85F, 135F, 200F};
    private static final Sensor[] SENSORS = {
        new Sensor("Full Frame", 36F), new Sensor("Super 35", 24.89F), new Sensor("APS-C", 23.6F),
        new Sensor("Micro 4/3", 17.3F), new Sensor("Super 16", 12.52F)
    };

    private final Supplier<Float> getter;
    private final Consumer<Float> setter;
    private final UITrackpad length;

    public UILensModule(Supplier<Float> getter, Consumer<Float> setter)
    {
        this.getter = getter;
        this.setter = setter;
        this.length = new UITrackpad((v) -> this.setLength(v.floatValue()));
        this.length.limit(1D, 5000D).values(0.5D, 0.1D, 5D);
        this.length.tooltip(UIKeys.CAMERA_PANELS_LENS_TOOLTIP);

        UIIcon presets = new UIIcon(Icons.GEAR, (b) -> this.getContext().replaceContextMenu((menu) ->
        {
            for (float lens : LENSES)
            {
                menu.action(Icons.CAMERA, IKey.constant((int) lens + " mm"), Math.abs(this.getLength() - lens) < 0.05F, () -> this.setLength(lens));
            }

            for (Sensor sensor : SENSORS)
            {
                menu.action(Icons.FRUSTUM, IKey.constant(sensor.name() + " (" + sensor.width() + " mm)"),
                    Math.abs(BBSSettings.editorSensorWidth.get() - sensor.width()) < 0.01F, () -> BBSSettings.editorSensorWidth.set(sensor.width()));
            }
        }));

        presets.tooltip(UIKeys.CAMERA_PANELS_LENS_PRESETS);

        this.column().vertical().stretch();
        this.add(UI.label(UIKeys.CAMERA_PANELS_LENS), UI.row(0, this.length, presets));
    }

    private static float getAspect()
    {
        return (float) BBSRendering.getVideoWidth() / BBSRendering.getVideoHeight();
    }

    private float getLength()
    {
        return CameraLens.toFocalLength(this.getter.get(), BBSSettings.editorSensorWidth.get(), getAspect());
    }

    private void setLength(float length)
    {
        this.setter.accept(CameraLens.toFov(length, BBSSettings.editorSensorWidth.get(), getAspect()));
    }

    @Override
    public void render(UIContext context)
    {
        /* The field of view also changes by its own field, by flying and by the cursor */
        if (!this.length.isFocused() && !this.length.isDragging())
        {
            float value = this.getLength();

            if (Math.abs(this.length.getValue() - value) > 0.0001D)
            {
                this.length.setValue(value);
            }
        }

        super.render(context);
    }

    private record Sensor(String name, float width)
    {}
}
