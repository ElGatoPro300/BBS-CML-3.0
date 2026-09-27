package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * View-plane (screen-facing) rotation drag.
 */
public class ViewRotateDrag extends DragStrategy
{
    private static final float ROTATE_SIGN = -1F;

    private final Vector3f viewLocalAxis = new Vector3f();
    private final Vector2f screenCenter = new Vector2f();

    private float lastScreenAngle;
    private float accumulatedDeg;

    public ViewRotateDrag(DragContext ctx)
    {
        super(ctx, TransformOp.ROTATE, null, null);
    }

    @Override
    public boolean isView()
    {
        return true;
    }

    @Override
    public String editingTargetLabel()
    {
        return UIKeys.TRANSFORMS_TARGET_VIEW.get();
    }

    @Override
    public float accumulatedRotateDeg()
    {
        return this.accumulatedDeg;
    }

    @Override
    public void begin(int mouseX, int mouseY)
    {
        GizmoDrag drag = this.ctx.drag();

        if (drag == null || this.ctx.transform() == null || this.refuseConstrainedRotation())
        {
            this.hasStart = false;

            return;
        }

        if (this.hasStart)
        {
            this.lastScreenAngle = RotationDragMath.screenAngle(this.screenCenter, mouseX, mouseY);

            return;
        }

        Matrix3f cameraBasis = drag.cameraBasis();

        if (cameraBasis == null || !drag.projectToScreen(drag.gizmoOrigin, this.screenCenter))
        {
            return;
        }

        Vector3f viewAxis = cameraBasis.getColumn(2, new Vector3f()).normalize();
        Matrix3f parentInverse = RotationDragMath.parentInverse(this.ctx, drag);

        if (parentInverse == null)
        {
            return;
        }

        parentInverse.transform(viewAxis, this.viewLocalAxis);

        if (this.viewLocalAxis.lengthSquared() < 1.0E-8F)
        {
            return;
        }

        this.viewLocalAxis.normalize();
        this.lastScreenAngle = RotationDragMath.screenAngle(this.screenCenter, mouseX, mouseY);
        this.accumulatedDeg = 0F;
        this.hasStart = true;
    }

    @Override
    public void update(int mouseX, int mouseY)
    {
        if (!this.hasStart || this.ctx.transform() == null)
        {
            return;
        }

        float current = RotationDragMath.screenAngle(this.screenCenter, mouseX, mouseY);
        float delta = RotationDragMath.wrapSeamRad(current - this.lastScreenAngle);

        this.lastScreenAngle = current;

        if (delta == 0F)
        {
            return;
        }

        this.accumulatedDeg += MathUtils.toDeg(delta * ROTATE_SIGN);

        Vector3f base = this.ctx.cache().rotate;
        Matrix3f deltaLocal = new Matrix3f().rotation(MathUtils.toRad(this.accumulatedDeg), this.viewLocalAxis);

        RotationDragMath.applyLocalDelta(this.ctx, deltaLocal, base);
    }

    @Override
    public void applyNumeric(double value)
    {
        if (this.refuseConstrainedRotation())
        {
            return;
        }

        this.numericAxisRotation(value, this.viewLocalAxis);
    }

    @Override
    public String readout()
    {
        return this.freeRotateReadout();
    }
}
