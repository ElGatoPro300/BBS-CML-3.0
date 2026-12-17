package mchorse.bbs_mod.utils;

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

        Vector4f p1 = inverse.transform(new Vector4f(ndcX, ndcY, 1F, 1F));
        Vector4f p0 = inverse.transform(new Vector4f(ndcX, ndcY, -1F, 1F));

        /* Under [0, 1] reverse-Z projections (Vulkan), ndcZ = -1 unprojects behind the eye (opposite w sign);
         * sample the far plane at ndcZ = 0 instead so the segment spans the visible frustum. */
        if (p0.w * p1.w <= 0F)
        {
            p0 = inverse.transform(new Vector4f(ndcX, ndcY, 0F, 1F));
        }

        if (Math.abs(p1.w) <= 1.0E-7F || !p1.isFinite() || !p0.isFinite())
        {
            return false;
        }

        Vector3f origin = new Vector3f(p1.x / p1.w, p1.y / p1.w, p1.z / p1.w);
        Vector3f direction;
        boolean infiniteFar = Math.abs(p0.w) <= 1.0E-7F;

        if (infiniteFar)
        {
            float sign = p1.w >= 0F ? 1F : -1F;
            direction = new Vector3f(p0.x * sign, p0.y * sign, p0.z * sign);
        }
        else
        {
            Vector3f other = new Vector3f(p0.x / p0.w, p0.y / p0.w, p0.z / p0.w);
            direction = other.sub(origin);
        }

        if (!origin.isFinite() || !direction.isFinite())
        {
            return false;
        }

        double lengthSquared = direction.lengthSquared();

        if (lengthSquared <= 0D)
        {
            return false;
        }

        double rawT = -((double) origin.x * direction.x + (double) origin.y * direction.y
            + (double) origin.z * direction.z) / lengthSquared;
        double t = infiniteFar ? Math.max(0D, rawT) : Math.clamp(rawT, 0D, 1D);
        double x = origin.x + t * direction.x;
        double y = origin.y + t * direction.y;
        double z = origin.z + t * direction.z;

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
