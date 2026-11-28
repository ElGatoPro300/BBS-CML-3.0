package mchorse.bbs_mod.film.converter.domain.math;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

public final class RotationMigrator
{
    private static final double DEG_TO_RAD = Math.PI / 180.0D;
    private static final double RAD_TO_DEG = 180.0D / Math.PI;
    private static final double POLE_EPSILON = 1.0E-4D;

    private RotationMigrator()
    {}

    public static record EulerAngles(double x, double y, double z)
    {}

    public static record Quaternion(double x, double y, double z, double w)
    {
        public Quaternion mul(Quaternion q)
        {
            return new Quaternion(
                this.w * q.x + this.x * q.w + this.y * q.z - this.z * q.y,
                this.w * q.y - this.x * q.z + this.y * q.w + this.z * q.x,
                this.w * q.z + this.x * q.y - this.y * q.x + this.z * q.w,
                this.w * q.w - this.x * q.x - this.y * q.y - this.z * q.z
            );
        }
    }

    public static Quaternion toQuaternionZYXDegrees(double rxDeg, double ryDeg, double rzDeg)
    {
        double halfX = rxDeg * DEG_TO_RAD * 0.5D;
        double halfY = ryDeg * DEG_TO_RAD * 0.5D;
        double halfZ = rzDeg * DEG_TO_RAD * 0.5D;

        double cx = Math.cos(halfX);
        double sx = Math.sin(halfX);
        double cy = Math.cos(halfY);
        double sy = Math.sin(halfY);
        double cz = Math.cos(halfZ);
        double sz = Math.sin(halfZ);

        return new Quaternion(
            sx * cy * cz - cx * sy * sz,
            cx * sy * cz + sx * cy * sz,
            cx * cy * sz - sx * sy * cz,
            cx * cy * cz + sx * sy * sz
        );
    }

    /**
     * Converts a Quaternion into continuous Euler ZYX degrees matching reference angles.
     */
    public static EulerAngles toCompatibleEulerZYXDegrees(Quaternion q, EulerAngles referenceDeg)
    {
        /* 3x3 rotation matrix (column-major matching JOML) */
        double x2 = q.x + q.x, y2 = q.y + q.y, z2 = q.z + q.z;
        double xx = q.x * x2, xy = q.x * y2, xz = q.x * z2;
        double yy = q.y * y2, yz = q.y * z2, zz = q.z * z2;
        double wx = q.w * x2, wy = q.w * y2, wz = q.w * z2;

        double m00 = 1.0D - (yy + zz);
        double m01 = xy + wz;
        double m02 = xz - wy;

        double m10 = xy - wz;
        double m11 = 1.0D - (xx + zz);
        double m12 = yz + wx;

        double m20 = xz + wy;
        double m21 = yz - wx;
        double m22 = 1.0D - (xx + yy);

        double sy = Math.max(-1.0D, Math.min(1.0D, -m02));
        double cy = Math.sqrt(Math.max(0.0D, 1.0D - sy * sy));

        double rawX, rawY, rawZ;

        if (cy > POLE_EPSILON)
        {
            rawX = Math.atan2(m12, m22);
            rawY = Math.atan2(sy, cy);
            rawZ = Math.atan2(m01, m00);
        }
        else
        {
            double refXRad = referenceDeg != null ? referenceDeg.x * DEG_TO_RAD : 0D;
            double refZRad = referenceDeg != null ? referenceDeg.z * DEG_TO_RAD : 0D;
            boolean north = sy > 0D;
            double determined = north ? Math.atan2(m10, m20) : Math.atan2(-m10, -m20);
            double combo = north ? refXRad - refZRad : refXRad + refZRad;
            double residual = wrapHalfTurn(determined - combo);

            rawX = refXRad + residual * 0.5D;
            rawY = north ? Math.PI * 0.5D : -Math.PI * 0.5D;
            rawZ = north ? refZRad - residual * 0.5D : refZRad + residual * 0.5D;
        }

        double branchRefX = referenceDeg != null ? referenceDeg.x * DEG_TO_RAD : 0D;
        double branchRefY = referenceDeg != null ? referenceDeg.y * DEG_TO_RAD : 0D;
        double branchRefZ = referenceDeg != null ? referenceDeg.z * DEG_TO_RAD : 0D;

        double halfTurn = Math.PI;
        double fullTurn = Math.PI * 2.0D;

        double ax = unwrapNear(rawX, branchRefX, fullTurn);
        double ay = unwrapNear(rawY, branchRefY, fullTurn);
        double az = unwrapNear(rawZ, branchRefZ, fullTurn);

        double bx = unwrapNear(rawX + halfTurn, branchRefX, fullTurn);
        double by = unwrapNear(halfTurn - rawY, branchRefY, fullTurn);
        double bz = unwrapNear(rawZ + halfTurn, branchRefZ, fullTurn);

        boolean flip = offsetL1(bx, by, bz, branchRefX, branchRefY, branchRefZ) < offsetL1(ax, ay, az, branchRefX, branchRefY, branchRefZ);

        double finalX = flip ? rawX + halfTurn : rawX;
        double finalY = flip ? halfTurn - rawY : rawY;
        double finalZ = flip ? rawZ + halfTurn : rawZ;

        double unwrapX = unwrapNear(finalX, branchRefX, fullTurn) * RAD_TO_DEG;
        double unwrapY = unwrapNear(finalY, branchRefY, fullTurn) * RAD_TO_DEG;
        double unwrapZ = unwrapNear(finalZ, branchRefZ, fullTurn) * RAD_TO_DEG;

        return new EulerAngles(unwrapX, unwrapY, unwrapZ);
    }

    private static double unwrapNear(double value, double reference, double period)
    {
        return value + Math.round((reference - value) / period) * period;
    }

    private static double wrapHalfTurn(double angle)
    {
        double fullTurn = Math.PI * 2.0D;
        return angle - Math.round(angle / fullTurn) * fullTurn;
    }

    private static double offsetL1(double x, double y, double z, double rx, double ry, double rz)
    {
        return Math.abs(x - rx) + Math.abs(y - ry) + Math.abs(z - rz);
    }

    public static EulerAngles foldRotations(EulerAngles r1, EulerAngles r2, EulerAngles referenceEuler)
    {
        if (r1 == null) r1 = new EulerAngles(0, 0, 0);
        if (r2 == null || (r2.x == 0 && r2.y == 0 && r2.z == 0))
        {
            return r1;
        }

        Quaternion q1 = toQuaternionZYXDegrees(r1.x, r1.y, r1.z);
        Quaternion q2 = toQuaternionZYXDegrees(r2.x, r2.y, r2.z);
        Quaternion qTotal = q1.mul(q2);

        EulerAngles ref = referenceEuler != null ? referenceEuler : new EulerAngles(r1.x + r2.x, r1.y + r2.y, r1.z + r2.z);

        return toCompatibleEulerZYXDegrees(qTotal, ref);
    }

    /** Fold only by explicit choice. Serialized angles are radians; compatibility math uses degrees. */
    public static EulerAngles processTransformMap(MapType transformMap, EulerAngles referenceEuler, MigrationContext context)
    {
        if (transformMap == null)
        {
            return referenceEuler;
        }

        EulerAngles primary = extractEuler(transformMap.get("r"));
        if (!context.unifiesRotations() || !transformMap.has("r2")) return primary;
        EulerAngles secondary = extractEuler(transformMap.get("r2"));
        if (transformMap.has("q"))
        {
            ListType q = transformMap.getList("q");
            Quaternion total = new Quaternion(q.getFloat(0), q.getFloat(1), q.getFloat(2), q.getFloat(3))
                .mul(toQuaternionZYXDegrees(secondary.x * RAD_TO_DEG, secondary.y * RAD_TO_DEG, secondary.z * RAD_TO_DEG));
            ListType result = new ListType();
            result.addFloat((float) total.x);
            result.addFloat((float) total.y);
            result.addFloat((float) total.z);
            result.addFloat((float) total.w);
            transformMap.put("q", result);
        }
        else
        {
            EulerAngles a = new EulerAngles(primary.x * RAD_TO_DEG, primary.y * RAD_TO_DEG, primary.z * RAD_TO_DEG);
            EulerAngles b = new EulerAngles(secondary.x * RAD_TO_DEG, secondary.y * RAD_TO_DEG, secondary.z * RAD_TO_DEG);
            EulerAngles reference = referenceEuler == null ? null
                : new EulerAngles(referenceEuler.x * RAD_TO_DEG, referenceEuler.y * RAD_TO_DEG, referenceEuler.z * RAD_TO_DEG);
            EulerAngles merged = foldRotations(a, b, reference);
            primary = new EulerAngles(merged.x * DEG_TO_RAD, merged.y * DEG_TO_RAD, merged.z * DEG_TO_RAD);
            transformMap.put("r", toListType(primary));
        }
        transformMap.remove("r2");
        context.addRotationFolded();
        return primary;
    }

    public static void processTransformKeyframes(ListType keyframesList, MigrationContext context)
    {
        if (keyframesList == null || keyframesList.isEmpty())
        {
            return;
        }

        EulerAngles eulerRef = null;

        for (BaseType element : keyframesList)
        {
            if (element instanceof MapType keyframeMap)
            {
                if (keyframeMap.has("value") && keyframeMap.get("value") instanceof MapType transformValueMap)
                {
                    eulerRef = processTransformMap(transformValueMap, eulerRef, context);
                }
            }
        }
    }

    public static EulerAngles extractEuler(BaseType data)
    {
        if (data instanceof ListType list && list.size() >= 3)
        {
            double x = list.get(0).asNumeric().doubleValue();
            double y = list.get(1).asNumeric().doubleValue();
            double z = list.get(2).asNumeric().doubleValue();

            return new EulerAngles(x, y, z);
        }

        return new EulerAngles(0, 0, 0);
    }

    public static ListType toListType(EulerAngles euler)
    {
        ListType list = new ListType();

        list.add(new FloatType((float) euler.x));
        list.add(new FloatType((float) euler.y));
        list.add(new FloatType((float) euler.z));

        return list;
    }
}
