package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransform;
import mchorse.bbs_mod.utils.Axis;

import java.util.function.BiConsumer;

/**
 * The transform editor of the pose (coloured axes, Space to move the three values of a row at once, the uniform scale
 * and the context menu with copy, paste and resets) for the volume of a Color Mask: position, size as the scale,
 * rotation and pivot. It only reports which parameter changed; the panel keys it or stores it.
 */
public class UIColorMaskTransform extends UITransform
{
    private static final String[] AXES = {"x", "y", "z"};

    private final BiConsumer<String, Float> write;

    /** @param write receives the id of the parameter ({@code position_x}, {@code size_y}...) and its new value */
    public UIColorMaskTransform(BiConsumer<String, Float> write)
    {
        super();

        this.write = write;
        this.w(1F);

        for (UITrackpad pad : new UITrackpad[] {this.sx, this.sy, this.sz})
        {
            pad.limit(0D, 100000D);
        }
    }

    /** Whether the three size values move together (Space held, or the uniform drag): a number then overwrites the expressions. */
    public boolean isUniform()
    {
        return this.isUniformScale();
    }

    @Override
    public void setT(Axis axis, double x, double y, double z)
    {
        this.report("position", axis, x, y, z);
    }

    @Override
    public void setS(Axis axis, double x, double y, double z)
    {
        this.report("size", axis, x, y, z);
    }

    @Override
    public void setR(Axis axis, double x, double y, double z)
    {
        this.report("rotation", axis, x, y, z);
    }

    @Override
    public void setP(Axis axis, double x, double y, double z)
    {
        this.report("pivot", axis, x, y, z);
    }

    /** The axis that changed, or all three when the whole row did (a paste, a reset, a uniform scale). */
    private void report(String kind, Axis axis, double x, double y, double z)
    {
        double[] values = {x, y, z};

        for (int i = 0; i < 3; i++)
        {
            if (axis == null || axis.ordinal() == i || (kind.equals("size") && this.isUniformScale()))
            {
                this.write.accept(kind + "_" + AXES[i], (float) values[i]);
            }
        }
    }
}
