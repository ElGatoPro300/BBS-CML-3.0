package mchorse.bbs_mod.effects.color.ui;

import mchorse.bbs_mod.effects.color.mask.SpatialColorMask.Vector;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITransform;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Axis;

/** Compact shared transform controls for a volume with no pivot or coordinate-space setting. */
public final class UIColorMaskTransform extends UITransform
{
    private final Runnable callback;

    public UIColorMaskTransform(Runnable callback)
    {
        this.callback = callback;
        this.remove(this.pivotRow);
        this.sx.limit(0D, Float.MAX_VALUE);
        this.sy.limit(0D, Float.MAX_VALUE);
        this.sz.limit(0D, Float.MAX_VALUE);
        this.context(menu ->
        {
            menu.action(Icons.ALL_DIRECTIONS, UIKeys.TRANSFORMS_CONTEXT_RESET_TRANSLATION, this::resetTranslation);
            menu.action(Icons.SCALE, UIKeys.TRANSFORMS_CONTEXT_RESET_SCALE, this::resetScale);
            menu.action(Icons.REFRESH, UIKeys.TRANSFORMS_CONTEXT_RESET_ROTATION, this::resetRotation);
        });
    }

    public Vector position()
    {
        return new Vector((float) this.tx.getValue(), (float) this.ty.getValue(), (float) this.tz.getValue());
    }

    public Vector rotation()
    {
        return new Vector((float) this.rx.getValue(), (float) this.ry.getValue(), (float) this.rz.getValue());
    }

    public Vector size()
    {
        return new Vector((float) this.sx.getValue(), (float) this.sy.getValue(), (float) this.sz.getValue());
    }

    @Override
    public void setT(Axis axis, double x, double y, double z)
    {
        this.fillT(x, y, z);
        this.callback.run();
    }

    @Override
    public void setS(Axis axis, double x, double y, double z)
    {
        this.fillS(Math.max(0D, x), Math.max(0D, y), Math.max(0D, z));
        this.callback.run();
    }

    @Override
    public void setR(Axis axis, double x, double y, double z)
    {
        this.fillR(x, y, z);
        this.callback.run();
    }

    @Override
    public void setP(Axis axis, double x, double y, double z)
    {}
}
