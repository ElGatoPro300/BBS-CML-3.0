package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.cubic.ik.ControlNames.Side;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * The IK debug overlay's look, drawn by {@code ModelIKDebug}.
 */
public class ValueIKDebug extends ValueModelDebug
{
    public final ValueDebugElement tip = this.element("tip", false, 0x4da3ff, 4F, ValueDebugElement.SHAPE_CROSS);
    public final ValueDebugElement target = this.element("target", 0xffffff, 4F, ValueDebugElement.SHAPE_SPHERE);
    public final ValueDebugElement pole = this.element("pole", 0xff8c26, 3F, ValueDebugElement.SHAPE_SPHERE);

    /** Whether the controls say with their color the side they are of, and with their shape what they move. */
    public final ValueBoolean sides = new ValueBoolean("sides", true);
    public final ValueInt left = new ValueInt("left", 0x4d8dff).color();
    public final ValueInt right = new ValueInt("right", 0xff5a4d).color();
    public final ValueInt center = new ValueInt("center", 0xffc821).color();

    public ValueIKDebug(String id)
    {
        super(id, true, true, 0xe6ebf2, 1F, false, 0xe6ebf2, 2.5F);

        this.add(this.sides);
        this.add(this.left);
        this.add(this.right);
        this.add(this.center);
    }

    public ValueInt getColor(Side side)
    {
        return switch (side)
        {
            case LEFT -> this.left;
            case RIGHT -> this.right;
            case CENTER -> this.center;
        };
    }
}
