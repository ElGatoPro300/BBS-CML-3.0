package mchorse.bbs_mod.client.structurepicker;

import net.minecraft.util.math.Vec3d;

/** Ray maths of the structure picker: where the crosshair meets a box, and where it comes closest to an axis. */
public final class StructurePickerRay
{
    private static final double EPSILON = 1.0E-9D;

    private StructurePickerRay()
    {}

    /** Distance along the ray to the box, or -1 when the ray misses it; the ray starts inside the box at 0. */
    public static double intersectBox(Vec3d origin, Vec3d direction, double minX, double minY, double minZ, double maxX, double maxY, double maxZ)
    {
        double near = 0D;
        double far = Double.MAX_VALUE;
        double[] o = {origin.x, origin.y, origin.z};
        double[] d = {direction.x, direction.y, direction.z};
        double[] min = {minX, minY, minZ};
        double[] max = {maxX, maxY, maxZ};

        for (int i = 0; i < 3; i++)
        {
            if (Math.abs(d[i]) < EPSILON)
            {
                if (o[i] < min[i] || o[i] > max[i])
                {
                    return -1D;
                }

                continue;
            }

            double t1 = (min[i] - o[i]) / d[i];
            double t2 = (max[i] - o[i]) / d[i];

            near = Math.max(near, Math.min(t1, t2));
            far = Math.min(far, Math.max(t1, t2));

            if (near > far)
            {
                return -1D;
            }
        }

        return near;
    }

    /** Where along the axis line (point + s * axis) the ray passes nearest to it: s, or NaN when they are parallel. */
    public static double closestOnAxis(Vec3d origin, Vec3d direction, Vec3d point, Vec3d axis)
    {
        Vec3d w = point.subtract(origin);
        double a = axis.dotProduct(axis);
        double b = axis.dotProduct(direction);
        double c = direction.dotProduct(direction);
        double d = axis.dotProduct(w);
        double e = direction.dotProduct(w);
        double denominator = a * c - b * b;

        if (Math.abs(denominator) < EPSILON)
        {
            return Double.NaN;
        }

        return (b * e - c * d) / denominator;
    }
}
