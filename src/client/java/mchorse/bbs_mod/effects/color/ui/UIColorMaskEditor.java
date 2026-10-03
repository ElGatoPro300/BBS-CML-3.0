package mchorse.bbs_mod.effects.color.ui;

import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;

/** Shared model/keyframe mask controls. The form panel only mounts the parent effect editor. */
public final class UIColorMaskEditor extends UIElement
{
    private final UIToggle enabled;
    private final UICirculate shape;
    private final UITrackpad[] position = new UITrackpad[3];
    private final UITrackpad[] rotation = new UITrackpad[3];
    private final UITrackpad[] size = new UITrackpad[3];
    private final UITrackpad softness;
    private final Consumer<SpatialColorMask> callback;

    public UIColorMaskEditor(Consumer<SpatialColorMask> callback)
    {
        this.callback = callback;
        this.enabled = new UIToggle(UIKeys.MODEL_COLOR_MASK_ENABLED, b -> this.changed());
        this.enabled.tooltip(UIKeys.MODEL_COLOR_MASK_HINT);
        this.shape = new UICirculate(b -> this.changed());
        this.shape.addLabel(UIKeys.MODEL_COLOR_MASK_BOX);
        this.shape.addLabel(UIKeys.MODEL_COLOR_MASK_ELLIPSOID);
        this.softness = new UITrackpad(v -> this.changed()).limit(0D, 1D).values(0.01D, 0.001D, 0.1D);
        this.column(5).vertical().stretch().height(0);
        this.add(this.enabled, this.shape,
            this.vectorRow(UIKeys.TRANSFORMS_TRANSLATE, this.position, false),
            this.vectorRow(UIKeys.TRANSFORMS_ROTATE, this.rotation, false),
            this.vectorRow(UIKeys.CAMERA_PANELS_IMAGE_SIZE, this.size, true),
            UI.labelRow(UIKeys.MODEL_COLOR_MASK_SOFTNESS, this.softness),
            UI.label(UIKeys.MODEL_COLOR_MASK_COMPATIBILITY).tooltip(UIKeys.MODEL_COLOR_MASK_HINT));
        this.setValue(SpatialColorMask.DISABLED);
    }

    private UIElement vectorRow(IKey label, UITrackpad[] controls, boolean positive)
    {
        for (int i = 0; i < controls.length; i++)
        {
            controls[i] = new UITrackpad(v -> this.changed()).values(0.01D, 0.001D, 0.1D);

            if (positive)
            {
                controls[i].limit(0D, Double.POSITIVE_INFINITY);
            }
        }

        return UI.column(2, UI.label(label), UI.row(controls));
    }

    public void setValue(SpatialColorMask value)
    {
        this.enabled.setValue(value.enabled());
        this.shape.setValue(value.shape().ordinal());
        this.setVector(this.position, value.position());
        this.setVector(this.rotation, value.rotation());
        this.setVector(this.size, value.size());
        this.softness.setValue(value.softness());
    }

    public SpatialColorMask getValue()
    {
        return new SpatialColorMask(this.enabled.getValue(), SpatialColorMask.Shape.values()[this.shape.getValue()],
            this.vector(this.position), this.vector(this.rotation), this.vector(this.size), (float) this.softness.getValue());
    }

    private void setVector(UITrackpad[] controls, SpatialColorMask.Vector vector)
    {
        controls[0].setValue(vector.x());
        controls[1].setValue(vector.y());
        controls[2].setValue(vector.z());
    }

    private SpatialColorMask.Vector vector(UITrackpad[] controls)
    {
        return new SpatialColorMask.Vector((float) controls[0].getValue(), (float) controls[1].getValue(), (float) controls[2].getValue());
    }

    private void changed()
    {
        this.callback.accept(this.getValue());
    }
}
