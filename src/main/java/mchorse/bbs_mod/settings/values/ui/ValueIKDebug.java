package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.cubic.ik.ControlNames;
import mchorse.bbs_mod.cubic.ik.ControlNames.Side;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * The IK debug overlay's look, drawn by {@code ModelIKDebug}.
 */
public class ValueIKDebug extends ValueModelDebug
{
    public final ValueDebugElement tip = this.element("tip", false, 0x4da3ff, 4F, ValueDebugElement.SHAPE_CROSS);
    public final ValueDebugElement target = this.element("target", 0xffffff, 6F, ValueDebugElement.SHAPE_SPHERE);
    public final ValueDebugElement pole = this.element("pole", 0xff8c26, 4.5F, ValueDebugElement.SHAPE_SPHERE);
    /** The bones shown as controllers, which no chain goes after. */
    public final ValueDebugElement controller = this.element("controller", 0xffd84d, 6.5F, ValueDebugElement.SHAPE_CUBE);

    /** How much is left of the opacity in the chains that are not the one of the bone being edited. */
    public final ValueFloat unselected = new ValueFloat("unselected", 0.5F, 0F, 1F);

    /** Whether the controls say with their shape if they are of a hand or of a foot. */
    public final ValueBoolean limbShapes = new ValueBoolean("limb_shapes", false);
    /** Whether the controls say with their color the side they are of. */
    public final ValueBoolean sides = new ValueBoolean("sides", false);
    public final ValueInt left = new ValueInt("left", 0x4d8dff).color();
    public final ValueInt right = new ValueInt("right", 0xff5a4d).color();
    public final ValueInt center = new ValueInt("center", 0xffc821).color();

    public ValueIKDebug(String id)
    {
        super(id, true, true, 0xe6ebf2, 1F, false, 0xe6ebf2, 2.5F);

        this.add(this.unselected);
        this.add(this.limbShapes);
        this.add(this.sides);
        this.add(this.left);
        this.add(this.right);
        this.add(this.center);
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        /* Saved before the marks grew: the sizes nobody changed grow too */
        if (data.isMap() && !data.asMap().has(this.outline.getId()))
        {
            grow(this.target, 4F);
            grow(this.pole, 3F);
            grow(this.controller, 5F);
        }

        /* Saved while the sides were on by default and gave the shapes too */
        if (data.isMap() && !data.asMap().has(this.limbShapes.getId()))
        {
            this.sides.reset();
        }
    }

    private static void grow(ValueDebugElement element, float before)
    {
        if (element.size.get() == before)
        {
            element.size.reset();
        }
    }

    /** The color of what a bone has no color of its own for. */
    public int getColor(ValueDebugElement element, String bone)
    {
        return this.sides.get() ? this.getColor(ControlNames.getSide(bone)).get() : element.color.get();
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
