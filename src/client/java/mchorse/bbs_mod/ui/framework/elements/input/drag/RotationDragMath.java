package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * Common Euler and Quaternion math routines shared by rotation drags.
 */
public final class RotationDragMath
{
    private RotationDragMath()
    {}

    public static float screenAngle(Vector2f center, int mouseX, int mouseY)
    {
        return (float) Math.atan2(mouseY - center.y, mouseX - center.x);
    }

    public static float wrapSeamRad(float delta)
    {
        if (delta > MathUtils.PI)
        {
            return delta - MathUtils.PI * 2F;
        }

        if (delta < -MathUtils.PI)
        {
            return delta + MathUtils.PI * 2F;
        }

        return delta;
    }

    public static Matrix3f eulerZYX(Vector3f radians)
    {
        return new Matrix3f().rotationZ(radians.z).rotateY(radians.y).rotateX(radians.x);
    }

    public static Vector3f cacheSourceEuler(DragContext ctx)
    {
        return sourceEuler(ctx.cache());
    }

    public static Vector3f sourceEuler(Transform transform)
    {
        return transform.rotationMode == Transform.RotationMode.QUATERNION
            ? Matrices.toEulerZYXRadians(transform.quat, new Vector3f())
            : new Vector3f(transform.rotate);
    }

    public static Matrix3f parentInverse(DragContext ctx, GizmoDrag drag)
    {
        return computeParentInverse(drag.rotateAxes, effectiveSourceEuler(ctx, drag));
    }

    public static Vector3f effectiveSourceEuler(DragContext ctx, GizmoDrag drag)
    {
        Vector3f source = cacheSourceEuler(ctx);

        if (ctx.cache().rotationMode != Transform.RotationMode.QUATERNION && drag != null)
        {
            source.add(drag.additiveRotationBase);
        }

        return source;
    }

    public static void applyLocalDelta(DragContext ctx, Matrix3f deltaLocal, Vector3f baseEuler)
    {
        if (ctx.transform().rotationMode == Transform.RotationMode.QUATERNION)
        {
            Quaternionf delta = new Quaternionf().setFromNormalized(deltaLocal);

            ctx.writeRotationQuat(delta.mul(new Quaternionf(ctx.cache().quat)));

            return;
        }

        GizmoDrag drag = ctx.drag();
        Vector3f add = drag == null ? new Vector3f() : drag.additiveRotationBase;
        Vector3f effectiveBase = new Vector3f(baseEuler).add(add);
        Vector3f effectiveWinding = new Vector3f(ctx.transform().rotate).add(add);

        Vector3f euler = Matrices.toCompatibleEulerZYXRadians(
            new Matrix3f(deltaLocal).mul(eulerZYX(effectiveBase)),
            effectiveBase,
            effectiveWinding,
            new Vector3f()
        ).sub(add);

        ctx.writeRotateDeg(MathUtils.toDeg(euler.x), MathUtils.toDeg(euler.y), MathUtils.toDeg(euler.z));
    }

    private static Matrix3f computeParentInverse(Matrix3f rotateAxes, Vector3f sourceRadians)
    {
        Matrix3f rotateAxesInverse = new Matrix3f(rotateAxes);

        if (Math.abs(rotateAxesInverse.determinant()) < 1.0E-4F)
        {
            return null;
        }

        return eulerAxes(sourceRadians).mul(rotateAxesInverse.invert());
    }

    private static Matrix3f eulerAxes(Vector3f rotateRadians)
    {
        Matrix3f axes = new Matrix3f();

        axes.setColumn(0, new Matrix3f().rotationZ(rotateRadians.z).rotateY(rotateRadians.y).transform(new Vector3f(1F, 0F, 0F)));
        axes.setColumn(1, new Matrix3f().rotationZ(rotateRadians.z).transform(new Vector3f(0F, 1F, 0F)));
        axes.setColumn(2, new Vector3f(0F, 0F, 1F));

        return axes;
    }
}
