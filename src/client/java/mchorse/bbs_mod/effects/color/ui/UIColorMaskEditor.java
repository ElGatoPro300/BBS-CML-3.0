package mchorse.bbs_mod.effects.color.ui;

import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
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
    private final UIColorMaskTransform transform;
    private final UIElement options;
    private final UITrackpad softness;
    private final Consumer<SpatialColorMask> callback;

    public UIColorMaskEditor(Consumer<SpatialColorMask> callback)
    {
        this.callback = callback;
        this.enabled = new UIToggle(UIKeys.MODEL_COLOR_MASK_ENABLED, b ->
        {
            this.updateOptions();
            this.changed();
        });
        this.enabled.tooltip(UIKeys.MODEL_COLOR_MASK_HINT);
        this.shape = new UICirculate(b -> this.changed());
        this.shape.addLabel(UIKeys.MODEL_COLOR_MASK_BOX);
        this.shape.addLabel(UIKeys.MODEL_COLOR_MASK_ELLIPSOID);
        this.softness = new UITrackpad(v -> this.changed()).limit(0D, 1D).values(0.01D, 0.001D, 0.1D);
        this.transform = new UIColorMaskTransform(this::changed);
        this.options = UI.column(5, this.shape, this.transform,
            UI.labelRow(UIKeys.MODEL_COLOR_MASK_SOFTNESS, this.softness));
        this.column(5).vertical().stretch().height(0);
        this.add(this.enabled);
        this.setValue(SpatialColorMask.DISABLED);
    }

    private void updateOptions()
    {
        this.remove(this.options);
        if (this.enabled.getValue()) this.add(this.options);
        UIElement parent = this.getParentContainer();
        if (parent != null) parent.resize();
    }

    public void setValue(SpatialColorMask value)
    {
        this.enabled.setValue(value.enabled());
        this.shape.setValue(value.shape().ordinal());
        this.transform.fillT(value.position().x(), value.position().y(), value.position().z());
        this.transform.fillR(value.rotation().x(), value.rotation().y(), value.rotation().z());
        this.transform.fillS(value.size().x(), value.size().y(), value.size().z());
        this.softness.setValue(value.softness());
        this.updateOptions();
    }

    public SpatialColorMask getValue()
    {
        return new SpatialColorMask(this.enabled.getValue(), SpatialColorMask.Shape.values()[this.shape.getValue()],
            this.transform.position(), this.transform.rotation(), this.transform.size(), (float) this.softness.getValue());
    }

    private void changed()
    {
        this.callback.accept(this.getValue());
    }
}
