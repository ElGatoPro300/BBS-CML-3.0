package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformChannels;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierAxisFields;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransform;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * The transform editor of the pose (coloured axes, Space to move the three values of a row at once, the uniform scale and the context
 * menu with copy, paste and resets) for the values of a Transform Overlay, with a row more for the second rotation. It only reports which
 * channel changed; the panel keys it or stores it.
 */
public class UIOverlayTransformGrid extends UITransform
{
    public final UITrackpad r2x;
    public final UITrackpad r2y;
    public final UITrackpad r2z;

    private final BiConsumer<String, Float> write;

    /** @param write receives the id of the channel ({@code translate_x}, {@code scale_y}...) and its new value */
    public UIOverlayTransformGrid(BiConsumer<String, Float> write)
    {
        super();

        this.write = write;
        this.w(1F);

        this.r2x = this.secondRotation(OverlayTransformChannels.ROTATE2.get(0), UIKeys.TRANSFORMS_ROTATE2, UIKeys.GENERAL_X, 0);
        this.r2y = this.secondRotation(OverlayTransformChannels.ROTATE2.get(1), UIKeys.TRANSFORMS_ROTATE2, UIKeys.GENERAL_Y, 1);
        this.r2z = this.secondRotation(OverlayTransformChannels.ROTATE2.get(2), UIKeys.TRANSFORMS_ROTATE2, UIKeys.GENERAL_Z, 2);

        UIIcon icon = new UIIcon(Icons.REFRESH, null);

        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        icon.disabledColor = Colors.WHITE;
        icon.hoverColor = Colors.WHITE;
        icon.setEnabled(false);

        UIElement row = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, icon, this.r2x, this.r2y, this.r2z);

        this.addAfter(this.rotateRow, row);
        this.h(5 * UIConstants.CONTROL_HEIGHT);
    }

    /** Puts the three values of the second rotation, in degrees. */
    public void fillR2(double x, double y, double z)
    {
        this.r2x.setValue(x);
        this.r2y.setValue(y);
        this.r2z.setValue(z);
    }

    @Override
    public void setT(Axis axis, double x, double y, double z)
    {
        this.report(OverlayTransformChannels.TRANSLATE, axis, false, x, y, z);
    }

    @Override
    public void setS(Axis axis, double x, double y, double z)
    {
        this.report(OverlayTransformChannels.SCALE, axis, this.isUniformScale(), x, y, z);
    }

    @Override
    public void setR(Axis axis, double x, double y, double z)
    {
        this.report(OverlayTransformChannels.ROTATE, axis, false, x, y, z);
    }

    @Override
    public void setP(Axis axis, double x, double y, double z)
    {
        this.report(OverlayTransformChannels.PIVOT, axis, false, x, y, z);
    }

    private UITrackpad secondRotation(String id, IKey title, IKey axis, int axisIndex)
    {
        UITrackpad pad = new UITrackpad((value) -> this.write.accept(id, value.floatValue())).degrees().onlyNumbers();

        pad.tooltip(IKey.constant("%s (%s)").format(title, axis));
        ModifierAxisFields.tint(pad, axisIndex);

        return pad;
    }

    /** The axis that changed, or all three when the whole row did (a paste, a reset, a uniform scale). */
    private void report(List<String> ids, Axis axis, boolean all, double x, double y, double z)
    {
        double[] values = {x, y, z};

        for (int i = 0; i < 3; i++)
        {
            if (axis == null || all || axis.ordinal() == i)
            {
                this.write.accept(ids.get(i), (float) values[i]);
            }
        }
    }
}
