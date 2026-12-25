package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoJacobian;
import mchorse.bbs_mod.ui.utils.GizmoTranslateSpeed;
import mchorse.bbs_mod.utils.Axis;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Screen-space (view-plane) translation drag.
 */
public class ScreenTranslateDrag extends TranslateDrag
{
    private static final float DEPTH_WHEEL_FACTOR = 0.05F;

    private final Matrix3f screenInverseJacobian = new Matrix3f();

    public ScreenTranslateDrag(DragContext ctx)
    {
        super(ctx, Axis.X, Axis.Y);
    }

    @Override
    public boolean isScreenTranslate()
    {
        return true;
    }

    @Override
    public boolean acceptsNumeric()
    {
        return false;
    }

    @Override
    public String editingTargetLabel()
    {
        return UIKeys.TRANSFORMS_TARGET_SCREEN.get();
    }

    @Override
    public void begin(int mouseX, int mouseY)
    {
        GizmoDrag drag = this.ctx.drag();

        if (drag == null || this.ctx.transform() == null)
        {
            this.hasStart = false;

            return;
        }

        Matrix3f cameraBasis = drag.cameraBasis();

        if (cameraBasis == null)
        {
            this.hasStart = false;

            return;
        }

        Vector3f right = cameraBasis.getColumn(0, new Vector3f()).normalize();
        Vector3f up = cameraBasis.getColumn(1, new Vector3f()).normalize();
        Vector3f forward = cameraBasis.getColumn(2, new Vector3f()).normalize();

        cameraBasis.setColumn(0, right);
        cameraBasis.setColumn(1, up);
        cameraBasis.setColumn(2, forward);

        Matrix3f inverse = GizmoJacobian.inverse(drag.translateJacobian);

        this.translateBasis.set(inverse).mul(cameraBasis);
        this.screenInverseJacobian.set(inverse);
        this.worldBasis.set(cameraBasis);
        this.planeNormal.set(forward);

        this.startTranslate.set(this.ctx.transform().translate);
        this.hasStart = drag.intersectPlane(mouseX, mouseY, this.planeNormal, this.startHit);
    }

    @Override
    public String readout()
    {
        Vector3f delta = new Vector3f(this.ctx.transform().translate).sub(this.startTranslate);

        return this.axisDeltaReadout(delta, true);
    }

    @Override
    public boolean scroll(UIContext context)
    {
        if (!this.hasStart || this.ctx.transform() == null)
        {
            return false;
        }

        GizmoDrag fresh = this.ctx.freshHotkeyDrag();

        if (fresh != null)
        {
            this.ctx.setDrag(fresh);
        }

        GizmoDrag drag = this.ctx.drag();

        if (drag == null)
        {
            return true;
        }

        this.begin(context.mouseX, context.mouseY);

        Vector3d ray = new Vector3d(drag.gizmoOrigin).sub(drag.cameraOrigin);
        double distance = ray.length();

        if (distance < 1.0E-4)
        {
            return true;
        }

        ray.div(distance);

        if (CameraUtils.isParallel(drag.projection))
        {
            /* Every point is seen from its own place, so it moves along the view */
            ray.set(drag.rayDirection(context.mouseX, context.mouseY, new Vector3f()));
        }

        float step = applyStepModifiers((float) (context.mouseWheel * distance * DEPTH_WHEEL_FACTOR))
            * GizmoTranslateSpeed.multiplier();

        Vector3f worldStep = new Vector3f((float) (ray.x * step), (float) (ray.y * step), (float) (ray.z * step));
        Vector3f translateStep = this.screenInverseJacobian.transform(new Vector3f(worldStep));
        Vector3f translate = this.ctx.transform().translate;

        this.ctx.writeTranslate(
            translate.x + translateStep.x,
            translate.y + translateStep.y,
            translate.z + translateStep.z
        );

        drag.gizmoOrigin.add(ray.x * step, ray.y * step, ray.z * step);
        this.startTranslate.set(this.ctx.transform().translate);
        drag.intersectPlane(context.mouseX, context.mouseY, this.planeNormal, this.startHit);

        this.ctx.refreshFields();

        return true;
    }
}
