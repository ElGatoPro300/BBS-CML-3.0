package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Arcball free-rotation drag strategy.
 */
public class ArcballDrag extends SphereDrag
{
    private final Vector3f viewWorld = new Vector3f();
    private final Matrix3f parentInverse = new Matrix3f();
    private final Vector3f startLocal = new Vector3f();
    private final Vector3f currentLocal = new Vector3f();
    private final Quaternionf accum = new Quaternionf();
    private float radius;
    private boolean anchored;

    public ArcballDrag(DragContext ctx)
    {
        super(ctx);
    }

    @Override
    public String editingTargetLabel()
    {
        return UIKeys.ENGINE_ROTATE_3D_SPHERE_MODE_ARCBALL.get();
    }

    @Override
    public void begin(int mouseX, int mouseY)
    {
        if (this.anchored)
        {
            this.accum.premul(new Quaternionf().rotationTo(this.startLocal, this.currentLocal));
            this.anchored = false;
        }

        GizmoDrag drag = this.ctx.drag();

        if (drag == null || this.ctx.transform() == null || this.refuseConstrainedRotation())
        {
            this.hasStart = false;

            return;
        }

        Matrix3f parentInverse = RotationDragMath.parentInverse(this.ctx, drag);
        float radius = this.ctx.sphereWorldRadius();

        if (parentInverse == null || radius <= 0F)
        {
            this.hasStart = false;

            return;
        }

        Vector3f view = new Vector3f(
            (float) (drag.cameraOrigin.x - drag.gizmoOrigin.x),
            (float) (drag.cameraOrigin.y - drag.gizmoOrigin.y),
            (float) (drag.cameraOrigin.z - drag.gizmoOrigin.z)
        );

        if (view.lengthSquared() < 1.0E-8F)
        {
            this.hasStart = false;

            return;
        }

        this.viewWorld.set(view.normalize());
        this.radius = radius;
        this.parentInverse.set(parentInverse);

        if (!this.captureScreenAxes(drag, parentInverse))
        {
            this.hasStart = false;

            return;
        }

        Vector3f grab = this.mapArcball(mouseX, mouseY, new Vector3f());

        if (grab == null)
        {
            this.hasStart = false;

            return;
        }

        this.parentInverse.transform(grab, this.startLocal).normalize();
        this.currentLocal.set(this.startLocal);
        this.anchored = true;
        this.hasStart = true;
    }

    private Vector3f mapArcball(int mouseX, int mouseY, Vector3f out)
    {
        GizmoDrag drag = this.ctx.drag();
        Vector3d hit = new Vector3d();

        if (!drag.intersectPlane(mouseX, mouseY, this.viewWorld, hit))
        {
            return null;
        }

        float px = (float) (hit.x - drag.gizmoOrigin.x);
        float py = (float) (hit.y - drag.gizmoOrigin.y);
        float pz = (float) (hit.z - drag.gizmoOrigin.z);
        float r = this.radius;
        float dSq = px * px + py * py + pz * pz;
        float z = dSq < r * r / 2F
            ? (float) Math.sqrt(r * r - dSq)
            : r * r / (2F * (float) Math.sqrt(dSq));

        out.set(this.viewWorld).mul(z).add(px, py, pz);

        return out.normalize();
    }

    @Override
    public void update(int mouseX, int mouseY)
    {
        if (!this.hasStart || this.ctx.transform() == null)
        {
            return;
        }

        Vector3f current = this.mapArcball(mouseX, mouseY, new Vector3f());

        if (current == null)
        {
            return;
        }

        this.parentInverse.transform(current, this.currentLocal).normalize();
        this.updateRotation();
    }

    @Override
    protected void updateRotation()
    {
        Vector3f source = this.ctx.cache().rotate;

        Quaternionf arc = new Quaternionf()
            .rotationTo(this.startLocal, this.currentLocal)
            .mul(this.accum);

        Matrix3f deltaLocal = new Matrix3f()
            .rotation(MathUtils.toRad(this.rollDeg), this.viewLocal)
            .rotate(arc);

        RotationDragMath.applyLocalDelta(this.ctx, deltaLocal, source);
    }
}
