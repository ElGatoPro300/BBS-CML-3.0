package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoRotateDebug;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Ring-based rotation drag around single axis handle.
 */
public class RingRotateDrag extends DragStrategy
{
    private final Vector3f axisDir = new Vector3f();
    private final Vector3f initialRingVec = new Vector3f();
    private final Vector2f screenCenter = new Vector2f();

    private float lastScreenAngle;
    private float rotateSign = 1F;
    private float accumulatedDeg;

    private final Vector3f startRotateDeg = new Vector3f();
    private boolean quatMode;
    private TransformSpace space = TransformSpace.LOCAL;
    private final Vector3f axisLocalParent = new Vector3f();
    private boolean channelPath;

    public RingRotateDrag(DragContext ctx, Axis axis)
    {
        super(ctx, TransformOp.ROTATE, axis, null);
    }

    @Override
    public Vector3f initialRingVec()
    {
        return this.initialRingVec;
    }

    @Override
    public Vector3f ringAxisDir()
    {
        return this.hasStart ? new Vector3f(this.axisDir) : null;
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

        this.space = this.ctx.space();
        this.quatMode = this.ctx.transform().rotationMode == Transform.RotationMode.QUATERNION;
        this.channelPath = false;

        Vector3f axisDir = drag.frameBasis(this.space).getColumn(this.axis.ordinal(), new Vector3f());

        if (axisDir.lengthSquared() < 1.0E-8F)
        {
            return;
        }

        axisDir.normalize();
        this.axisDir.set(axisDir);

        if (!drag.projectToScreen(drag.gizmoOrigin, this.screenCenter))
        {
            return;
        }

        this.lastScreenAngle = RotationDragMath.screenAngle(this.screenCenter, mouseX, mouseY);

        Vector3f intoScreen = new Vector3f(
            (float) (drag.gizmoOrigin.x - drag.cameraOrigin.x),
            (float) (drag.gizmoOrigin.y - drag.cameraOrigin.y),
            (float) (drag.gizmoOrigin.z - drag.cameraOrigin.z)
        );

        this.rotateSign = Math.signum(axisDir.dot(intoScreen));

        if (this.rotateSign == 0F)
        {
            this.rotateSign = 1F;
        }

        this.initialRingVec.set(this.computeStartRingVec(mouseX, mouseY, axisDir));
        this.accumulatedDeg = 0F;

        Vector3f source = RotationDragMath.cacheSourceEuler(this.ctx);

        this.startRotateDeg.set(
            MathUtils.toDeg(source.x),
            MathUtils.toDeg(source.y),
            MathUtils.toDeg(source.z)
        );

        boolean channelOnly = this.ctx.rotationChannelOnly() && !this.quatMode;

        if (!this.channelPath)
        {
            Matrix3f parentInverse = channelOnly ? null : RotationDragMath.parentInverse(this.ctx, drag);

            if (parentInverse != null)
            {
                parentInverse.transform(this.axisDir, this.axisLocalParent);
            }

            if (parentInverse == null || this.axisLocalParent.lengthSquared() < 1.0E-8F)
            {
                if (!channelOnly && ((this.space != TransformSpace.LOCAL && this.space != TransformSpace.PARENT) || this.quatMode))
                {
                    return;
                }

                this.channelPath = true;

                Vector3f channelAxis = drag.rotateAxes.getColumn(this.axis.ordinal(), new Vector3f());

                if (channelAxis.lengthSquared() >= 1.0E-8F)
                {
                    channelAxis.normalize();
                    this.axisDir.set(channelAxis);
                    this.rotateSign = Math.signum(channelAxis.dot(intoScreen));

                    if (this.rotateSign == 0F)
                    {
                        this.rotateSign = 1F;
                    }

                    this.initialRingVec.set(this.computeStartRingVec(mouseX, mouseY, channelAxis));
                }
            }
            else
            {
                this.axisLocalParent.normalize();
            }
        }

        GizmoRotateDebug.note("ring axis={} space={} quat={} channelPath={} axisDir={} axisLocalParent={} sign={}", this.axis, this.space,
            this.quatMode, this.channelPath, this.axisDir, this.axisLocalParent, this.rotateSign);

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
        this.accumulatedDeg += MathUtils.toDeg(delta) * this.rotateSign;

        if (!this.channelPath)
        {
            float sweepDeg = (float) this.snapValue(this.accumulatedDeg);
            Matrix3f deltaLocal = new Matrix3f().rotation(MathUtils.toRad(sweepDeg), this.axisLocalParent);

            RotationDragMath.applyLocalDelta(this.ctx, deltaLocal, this.ctx.cache().rotate);

            return;
        }

        float rx = this.startRotateDeg.x;
        float ry = this.startRotateDeg.y;
        float rz = this.startRotateDeg.z;

        switch (this.axis)
        {
            case X: rx = (float) this.snapValue(rx + this.accumulatedDeg); break;
            case Y: ry = (float) this.snapValue(ry + this.accumulatedDeg); break;
            case Z: rz = (float) this.snapValue(rz + this.accumulatedDeg); break;
        }

        if (this.quatMode)
        {
            this.ctx.writeRotationQuat(Matrices.toQuaternionZYXDegrees(rx, ry, rz));
        }
        else
        {
            this.ctx.writeRotateDeg(rx, ry, rz);
        }
    }

    private double snapValue(double value)
    {
        if (!this.ctx.shouldSnap(TransformOp.ROTATE))
        {
            return value;
        }

        return snap(value, BBSSettings.snapRotate.get());
    }

    private Vector3f computeStartRingVec(int mouseX, int mouseY, Vector3f axisDir)
    {
        GizmoDrag drag = this.ctx.drag();
        Vector3f ring = new Vector3f();
        Vector3d hit = new Vector3d();

        if (drag.intersectPlane(mouseX, mouseY, axisDir, hit))
        {
            ring.set(
                (float) (hit.x - drag.gizmoOrigin.x),
                (float) (hit.y - drag.gizmoOrigin.y),
                (float) (hit.z - drag.gizmoOrigin.z)
            );

            float along = ring.dot(axisDir);

            ring.sub(new Vector3f(axisDir).mul(along));
        }

        if (ring.lengthSquared() < 1.0E-8F)
        {
            Vector3f fallback = Math.abs(axisDir.y) < 0.9F ? new Vector3f(0F, 1F, 0F) : new Vector3f(1F, 0F, 0F);

            axisDir.cross(fallback, ring);
        }

        return ring.normalize();
    }

    @Override
    public void applyNumeric(double value)
    {
        if (this.refuseConstrainedRotation())
        {
            return;
        }

        if (!this.channelPath)
        {
            this.numericAxisRotation(value, this.axisLocalParent);

            return;
        }

        this.numericRotate(value);
    }

    @Override
    public String readout()
    {
        return String.format("%.1f°", this.accumulatedDeg);
    }
}
