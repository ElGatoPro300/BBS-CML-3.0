package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

/** Optional editor row. Visibility never controls the saved transform or its rendering. */
public final class UISecondaryRotation extends UIElement
{
    public final UITrackpad x;
    public final UITrackpad y;
    public final UITrackpad z;
    private final UIPropTransform host;

    public UISecondaryRotation(UIPropTransform host)
    {
        this.host = host;
        this.x = this.field(Axis.X, UIKeys.GENERAL_X, Colors.RED);
        this.y = this.field(Axis.Y, UIKeys.GENERAL_Y, Colors.GREEN);
        this.z = this.field(Axis.Z, UIKeys.GENERAL_Z, Colors.BLUE);
        UIIcon icon = new UIIcon(Icons.REFRESH, null);
        icon.wh(UIConstants.CONTROL_HEIGHT, UIConstants.CONTROL_HEIGHT);
        icon.tooltip(UIKeys.TRANSFORMS_ROTATE2);
        this.row(2).height(UIConstants.CONTROL_HEIGHT);
        this.add(icon, this.x, this.y, this.z);
        this.setVisible(false);
        this.context(menu ->
        {
            menu.action(Icons.CLOSE, UIKeys.TRANSFORMS_CONTEXT_RESET_ROTATION2, () -> this.host.setR2(null, 0D, 0D, 0D));
            menu.action(Icons.REFRESH, UIKeys.TRANSFORMS_CONTEXT_INVERT_ROTATION2,
                () -> this.host.setR2(null, -this.x.value, -this.y.value, -this.z.value));
        });
    }

    private UITrackpad field(Axis axis, IKey label, int color)
    {
        UITrackpad field = new UITrackpad(value -> this.host.setR2(axis,
            axis == Axis.X ? value : this.x.value,
            axis == Axis.Y ? value : this.y.value,
            axis == Axis.Z ? value : this.z.value)).degrees().onlyNumbers();
        field.tooltip(IKey.constant("%s (%s)").format(UIKeys.TRANSFORMS_ROTATE2, label));
        field.textbox.setColor(color);
        field.getEvents().register(UITrackpadDragEndEvent.class, event -> this.host.endGesture());
        return field;
    }

    public void fill(Transform transform)
    {
        this.x.setValue(transform == null ? 0D : MathUtils.toDeg(transform.rotate2.x));
        this.y.setValue(transform == null ? 0D : MathUtils.toDeg(transform.rotate2.y));
        this.z.setValue(transform == null ? 0D : MathUtils.toDeg(transform.rotate2.z));
    }
}
