package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Trackball free-rotation drag strategy.
 */
public class TrackballDrag extends SphereDrag
{
    private int lastX;
    private int lastY;

    private float accumX;
    private float accumY;

    public TrackballDrag(DragContext ctx)
    {
        super(ctx);
    }

    @Override
    public String editingTargetLabel()
    {
        return UIKeys.ENGINE_ROTATE_3D_SPHERE_MODE_TRACKBALL.get();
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

        Matrix3f parentInverse = RotationDragMath.parentInverse(this.ctx, drag);

        if (parentInverse == null || !this.captureScreenAxes(drag, parentInverse))
        {
            this.hasStart = false;

            return;
        }

        this.lastX = mouseX;
        this.lastY = mouseY;
        this.hasStart = true;
    }

    @Override
    public void update(int mouseX, int mouseY)
    {
        if (!this.hasStart || this.ctx.transform() == null)
        {
            return;
        }

        int dx = mouseX - this.lastX;
        int dy = mouseY - this.lastY;

        this.lastX = mouseX;
        this.lastY = mouseY;

        if (dx == 0 && dy == 0)
        {
            return;
        }

        this.accumX += dx;
        this.accumY += dy;

        this.updateRotation();
    }

    @Override
    protected void updateRotation()
    {
        float sensitivity = BBSSettings.trackballSensitivity.get();
        float yaw = MathUtils.toRad(this.accumX * sensitivity);
        float pitch = MathUtils.toRad(this.accumY * sensitivity);
        float roll = MathUtils.toRad(this.rollDeg);

        Vector3f source = this.ctx.cache().rotate;

        Matrix3f deltaLocal = new Matrix3f()
            .rotation(roll, this.viewLocal)
            .rotate(yaw, this.upLocal.x, this.upLocal.y, this.upLocal.z)
            .rotate(pitch, this.rightLocal.x, this.rightLocal.y, this.rightLocal.z);

        RotationDragMath.applyLocalDelta(this.ctx, deltaLocal, source);
    }

    @Override
    public String readout()
    {
        float sensitivity = BBSSettings.trackballSensitivity.get();

        return String.format("X %+.1f°  Y %+.1f°  Z %+.1f°",
            this.accumY * sensitivity,
            this.accumX * sensitivity,
            this.rollDeg
        );
    }
}
