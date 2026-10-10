package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoJacobian;
import mchorse.bbs_mod.ui.utils.GizmoTranslateSpeed;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Ray-based translation drag along axis or plane.
 */
public class TranslateDrag extends DragStrategy
{
    protected final Matrix3f worldBasis = new Matrix3f();
    protected final Matrix3f translateBasis = new Matrix3f();

    protected final Vector3f planeNormal = new Vector3f();
    protected final Vector3d startHit = new Vector3d();
    protected final Vector3f startTranslate = new Vector3f();

    public TranslateDrag(DragContext ctx, Axis axis, Axis axis2)
    {
        super(ctx, TransformOp.TRANSLATE, axis, axis2);
    }

    @Override
    public void begin(int mouseX, int mouseY)
    {
        GizmoDrag drag = this.ctx.drag();
        Transform transform = this.ctx.transform();

        if (drag == null || transform == null)
        {
            this.hasStart = false;

            return;
        }

        Matrix3f jacobian = new Matrix3f(drag.translateJacobian);
        Matrix3f basis = drag.frameBasis(this.ctx.space());

        this.translateBasis.set(GizmoJacobian.inverse(jacobian)).mul(basis);
        this.worldBasis.set(basis);

        if (this.axis2 == null)
        {
            drag.planeNormalForAxis(mouseX, mouseY, this.worldBasis, this.axis, this.planeNormal);
        }
        else
        {
            drag.planeNormalForPlane(this.worldBasis, this.axis, this.axis2, this.planeNormal);
        }

        this.startTranslate.set(transform.translate);
        this.hasStart = drag.intersectPlane(mouseX, mouseY, this.planeNormal, this.startHit);
    }

    @Override
    public void update(int mouseX, int mouseY)
    {
        if (!this.hasStart || this.ctx.transform() == null)
        {
            return;
        }

        Vector3d hit = new Vector3d();

        if (!this.ctx.drag().intersectPlane(mouseX, mouseY, this.planeNormal, hit))
        {
            return;
        }

        Vector3f delta = new Vector3f(
            (float) (hit.x - this.startHit.x),
            (float) (hit.y - this.startHit.y),
            (float) (hit.z - this.startHit.z)
        );

        Vector3f result = new Vector3f();

        this.accumulateAlongAxis(delta, this.axis, result);

        if (this.axis2 != null)
        {
            this.accumulateAlongAxis(delta, this.axis2, result);
        }

        float speed = GizmoTranslateSpeed.multiplier();

        this.ctx.writeTranslate(
            this.startTranslate.x + result.x * speed,
            this.startTranslate.y + result.y * speed,
            this.startTranslate.z + result.z * speed
        );
    }

    protected void accumulateAlongAxis(Vector3f delta, Axis axis, Vector3f out)
    {
        Vector3f worldAxis = new Vector3f();

        this.worldBasis.getColumn(axis.ordinal(), worldAxis);

        float lenSq = worldAxis.lengthSquared();

        if (lenSq < 1.0E-12F)
        {
            return;
        }

        float t = worldAxis.dot(delta) / lenSq;

        Vector3f translateAxis = new Vector3f();

        this.translateBasis.getColumn(axis.ordinal(), translateAxis);

        if (this.ctx.shouldSnap(TransformOp.TRANSLATE))
        {
            float length = translateAxis.length();

            if (length > 1.0E-8F)
            {
                t = (float) (snap(t * length, BBSSettings.snapTranslate.get()) / length);
            }
        }

        out.add(translateAxis.mul(t));
    }

    @Override
    public void applyNumeric(double value)
    {
        this.numericTranslate(value);
    }

    @Override
    public String readout()
    {
        Vector3f delta = new Vector3f(this.ctx.transform().translate).sub(this.startTranslate);

        return this.axisDeltaReadout(delta, false);
    }
}
