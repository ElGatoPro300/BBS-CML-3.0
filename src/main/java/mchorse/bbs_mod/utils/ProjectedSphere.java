package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.platform.ClipRay;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Pure projection math for a sphere centered at the local origin. */
public final class ProjectedSphere
{
    private ProjectedSphere()
    {}

    /** Tests the visible near-to-far cursor segment in the sphere's local space. */
    public static boolean contains(Matrix4f mvp, float radius, float ndcX, float ndcY)
    {
        if (radius <= 0F || !mvp.isFinite())
        {
            return false;
        }

        Matrix4f inverse = new Matrix4f(mvp).invert();

        if (!inverse.isFinite())
        {
            return false;
        }

        Vector4f from = ClipRay.near(inverse, ndcX, ndcY);
        Vector4f to = ClipRay.far(inverse, ndcX, ndcY, from);
        boolean endless = Math.abs(to.w) <= ClipRay.ENDLESS;
        Vector3f near = new Vector3f(from.x, from.y, from.z).div(from.w);
        Vector3f direction = new Vector3f(to.x, to.y, to.z);

        /* What has no end only says which way it goes, and the sign of the near one says which one that is */
        if (endless)
        {
            direction.mul(Math.signum(from.w));
        }
        else
        {
            direction.div(to.w).sub(near);
        }

        if (!near.isFinite() || !direction.isFinite())
        {
            return false;
        }

        double lengthSquared = direction.lengthSquared();

        if (lengthSquared <= 0D)
        {
            return false;
        }

        double closest = -((double) near.x * direction.x + (double) near.y * direction.y
            + (double) near.z * direction.z) / lengthSquared;
        double t = endless ? Math.max(0D, closest) : MathUtils.clamp(closest, 0D, 1D);
        double x = near.x + t * direction.x;
        double y = near.y + t * direction.y;
        double z = near.z + t * direction.z;

        return x * x + y * y + z * z <= (double) radius * radius;
    }

    /** Conservative screen radius enclosing the exact projected X/Y bounds. */
    public static float screenRadius(Matrix4f mvp, float radius, float width, float height)
    {
        if (radius <= 0F || width <= 0F || height <= 0F || !mvp.isFinite())
        {
            return 0F;
        }

        Vector4f w = mvp.getRow(3, new Vector4f());

        if (w.w <= 0F)
        {
            return 0F;
        }

        double denominator = (double) w.w * w.w - (double) radius * radius
            * ((double) w.x * w.x + (double) w.y * w.y + (double) w.z * w.z);

        if (denominator <= 0D)
        {
            /* The sphere crosses the eye plane; its visible footprint can fill the viewport. */
            return Float.POSITIVE_INFINITY;
        }

        double dx = axisExtent(mvp.getRow(0, new Vector4f()), w, radius, denominator) * width * 0.5D;
        double dy = axisExtent(mvp.getRow(1, new Vector4f()), w, radius, denominator) * height * 0.5D;

        return (float) Math.hypot(dx, dy);
    }

    private static double axisExtent(Vector4f axis, Vector4f w, float radius, double denominator)
    {
        /* Tangency of (axis.xyz - t * w.xyz) dot p + axis.w - t * w.w = 0
         * to the local sphere gives the two exact projected coordinate extrema. */
        double radiusSquared = (double) radius * radius;
        double middle = (double) axis.w * w.w - radiusSquared
            * ((double) axis.x * w.x + (double) axis.y * w.y + (double) axis.z * w.z);
        double constant = (double) axis.w * axis.w - radiusSquared
            * ((double) axis.x * axis.x + (double) axis.y * axis.y + (double) axis.z * axis.z);
        double root = Math.sqrt(Math.max(0D, middle * middle - denominator * constant));
        double center = axis.w / (double) w.w;

        return Math.max(Math.abs((middle - root) / denominator - center),
            Math.abs((middle + root) / denominator - center));
    }
}
