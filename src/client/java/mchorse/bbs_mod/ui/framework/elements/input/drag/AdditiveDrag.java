package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

/**
 * Additive (cursor motion delta) fallback drag strategy.
 */
public class AdditiveDrag extends DragStrategy
{
    private final boolean scaleAll;
    private int lastX;
    private int lastY;

    private final Vector3f quatBaseDeg = new Vector3f();
    private float quatSweepDeg;

    public AdditiveDrag(DragContext ctx, TransformOp op, Axis axis, Axis axis2, boolean scaleAll)
    {
        super(ctx, op, axis, axis2);

        this.scaleAll = scaleAll;
    }

    @Override
    public boolean isScaleAll()
    {
        return this.scaleAll;
    }

    @Override
    public boolean usesFineCursor()
    {
        return false;
    }

    @Override
    public boolean acceptsNumeric()
    {
        return this.op != TransformOp.ROTATE || this.axis != null;
    }

    @Override
    public void begin(int mouseX, int mouseY)
    {
        if (!this.hasStart && this.op == TransformOp.ROTATE && this.isQuatRotate())
        {
            Vector3f base = Matrices.toEulerZYXRadians(this.ctx.cache().quat, new Vector3f());

            this.quatBaseDeg.set(MathUtils.toDeg(base.x), MathUtils.toDeg(base.y), MathUtils.toDeg(base.z));
            this.quatSweepDeg = 0F;
        }

        this.lastX = mouseX;
        this.lastY = mouseY;
        this.hasStart = true;
    }

    private boolean isQuatRotate()
    {
        Transform transform = this.ctx.transform();

        return transform != null && transform.rotationMode == Transform.RotationMode.QUATERNION;
    }

    /** Mouse delta for this step — Y axis can use vertical motion when the setting is off (2.2). */
    private float mouseDelta(int mouseX, int mouseY)
    {
        int dx = mouseX - this.lastX;
        int dy = mouseY - this.lastY;

        this.lastX = mouseX;
        this.lastY = mouseY;

        boolean yHorizontal = BBSSettings.gizmoYAxisHorizontal == null || BBSSettings.gizmoYAxisHorizontal.get();

        if (this.axis == Axis.Y && !yHorizontal && this.axis2 == null)
        {
            return -dy;
        }

        return dx;
    }

    @Override
    public void update(int mouseX, int mouseY)
    {
        Transform transform = this.ctx.transform();

        if (transform == null)
        {
            return;
        }

        float delta = this.mouseDelta(mouseX, mouseY);

        if (this.refuseConstrainedRotation())
        {
            return;
        }

        boolean all = this.op == TransformOp.SCALE && this.scaleAll;
        float factor = this.ctx.additiveFactor(this.op) * (Window.isShiftPressed() ? FINE_DRAG_FACTOR : 1F);

        if (this.op == TransformOp.TRANSLATE)
        {
            Vector3f offset = this.spaceTranslateOffset(factor * delta, this.axis, this.axis2);

            if (offset == null && this.ctx.space().isLocal())
            {
                offset = this.ctx.localTranslateVector(factor * delta, this.axis);

                if (this.axis2 != null)
                {
                    offset.add(this.ctx.localTranslateVector(factor * delta, this.axis2));
                }
            }

            if (offset != null)
            {
                Vector3f live = transform.translate;

                this.ctx.writeTranslate(live.x + offset.x, live.y + offset.y, live.z + offset.z);

                return;
            }
        }

        if (this.op == TransformOp.ROTATE && this.isQuatRotate())
        {
            this.quatSweepDeg += factor * delta;

            Vector3f rotated = new Vector3f(this.quatBaseDeg);

            if (this.axis == Axis.X || this.axis2 == Axis.X) rotated.x += this.quatSweepDeg;
            if (this.axis == Axis.Y || this.axis2 == Axis.Y) rotated.y += this.quatSweepDeg;
            if (this.axis == Axis.Z || this.axis2 == Axis.Z) rotated.z += this.quatSweepDeg;

            this.ctx.writeRotationQuat(Matrices.toQuaternionZYXDegrees(rotated.x, rotated.y, rotated.z));

            return;
        }

        Vector3f live = this.liveValue(transform);
        Vector3f value = new Vector3f(live);

        if (this.op == TransformOp.ROTATE)
        {
            value.mul(180F / MathUtils.PI);
        }

        if (this.axis == Axis.X || all) value.x += factor * delta;
        if (this.axis == Axis.Y || all) value.y += factor * delta;
        if (this.axis == Axis.Z || all) value.z += factor * delta;
        if (!all && this.axis2 == Axis.X) value.x += factor * delta;
        if (!all && this.axis2 == Axis.Y) value.y += factor * delta;
        if (!all && this.axis2 == Axis.Z) value.z += factor * delta;

        switch (this.op)
        {
            case TRANSLATE:
                this.ctx.writeTranslate(value.x, value.y, value.z);
                break;
            case SCALE:
                this.ctx.writeScale(value.x, value.y, value.z);
                break;
            default:
                this.ctx.writeRotateDeg(value.x, value.y, value.z);
                break;
        }
    }

    private Vector3f liveValue(Transform transform)
    {
        if (this.op == TransformOp.SCALE)
        {
            return transform.scale;
        }

        if (this.op == TransformOp.ROTATE)
        {
            return transform.rotate;
        }

        return transform.translate;
    }

    @Override
    public void applyNumeric(double value)
    {
        if (this.refuseConstrainedRotation())
        {
            return;
        }

        switch (this.op)
        {
            case TRANSLATE:
                this.numericTranslate(value);
                break;
            case SCALE:
                this.numericScale(value, this.scaleAll);
                break;
            default:
                this.numericRotate(value);
                break;
        }
    }

    @Override
    public String readout()
    {
        Transform transform = this.ctx.transform();
        Transform cache = this.ctx.cache();

        if (this.op == TransformOp.TRANSLATE)
        {
            return this.axisDeltaReadout(new Vector3f(transform.translate).sub(cache.translate), false);
        }

        if (this.op == TransformOp.SCALE)
        {
            return this.axisDeltaReadout(new Vector3f(transform.scale).sub(cache.scale), this.scaleAll);
        }

        if (this.axis == null)
        {
            return null;
        }

        if (this.isQuatRotate())
        {
            return String.format("%.1f°", this.quatSweepDeg);
        }

        Vector3f now = transform.rotate;
        Vector3f start = cache.rotate;
        float delta = this.axis == Axis.X ? now.x - start.x : (this.axis == Axis.Y ? now.y - start.y : now.z - start.z);

        return String.format("%.1f°", MathUtils.toDeg(delta));
    }
}
