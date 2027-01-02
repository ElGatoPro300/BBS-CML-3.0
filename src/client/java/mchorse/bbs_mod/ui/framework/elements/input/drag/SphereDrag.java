package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Axis;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Shared base class for 3D sphere rotation drags (Trackball and Arcball).
 */
public abstract class SphereDrag extends DragStrategy
{
    protected final Vector3f rightLocal = new Vector3f();
    protected final Vector3f upLocal = new Vector3f();
    protected final Vector3f viewLocal = new Vector3f();

    protected float rollDeg;
    protected Axis numericAxis = Axis.X;

    protected SphereDrag(DragContext ctx)
    {
        super(ctx, TransformOp.ROTATE, null, null);
    }

    @Override
    public boolean isSphere()
    {
        return true;
    }

    protected abstract void updateRotation();

    protected boolean captureScreenAxes(GizmoDrag drag, Matrix3f parentInverse)
    {
        Matrix3f cameraBasis = drag.cameraBasis();

        if (cameraBasis == null)
        {
            return false;
        }

        Vector3f right = cameraBasis.getColumn(0, new Vector3f()).normalize();
        Vector3f up = cameraBasis.getColumn(1, new Vector3f()).normalize();
        Vector3f view = cameraBasis.getColumn(2, new Vector3f()).normalize();

        parentInverse.transform(right, this.rightLocal);
        parentInverse.transform(up, this.upLocal);
        parentInverse.transform(view, this.viewLocal);

        if (this.rightLocal.lengthSquared() < 1.0E-8F || this.upLocal.lengthSquared() < 1.0E-8F)
        {
            return false;
        }

        this.rightLocal.normalize();
        this.upLocal.normalize();
        this.viewLocal.normalize();

        return true;
    }

    @Override
    public boolean scroll(UIContext context)
    {
        if (!this.hasStart || this.ctx.transform() == null)
        {
            return false;
        }

        this.rollDeg += applyStepModifiers((float) (context.mouseWheel * TRACKBALL_WHEEL_DEG));
        this.updateRotation();

        return true;
    }

    @Override
    public boolean handleNumericAxisKey(int key)
    {
        if (key == InputCodes.KEY_X || key == InputCodes.KEY_Y)
        {
            this.numericAxis = key == InputCodes.KEY_Y ? Axis.Y : Axis.X;

            return true;
        }

        return false;
    }

    @Override
    public String numericPrefix()
    {
        return this.numericAxis == Axis.Y ? "X" : "Y";
    }

    @Override
    public void applyNumeric(double value)
    {
        if (this.refuseConstrainedRotation())
        {
            return;
        }

        this.numericAxisRotation(value, this.numericAxis == Axis.Y ? this.rightLocal : this.upLocal);
    }

    @Override
    public String readout()
    {
        return this.freeRotateReadout();
    }
}
