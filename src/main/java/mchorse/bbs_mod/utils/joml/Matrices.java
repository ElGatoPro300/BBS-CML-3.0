package mchorse.bbs_mod.utils.joml;

import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.pose.Transform.RotationMode;

import org.joml.Matrix3d;
import org.joml.Matrix3f;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class Matrices
{
    public static final Matrix3f EMPTY_3F = new Matrix3f();
    public static final Matrix3d EMPTY_3D = new Matrix3d();
    public static final Matrix4f EMPTY_4F = new Matrix4f();
    public static final Matrix4d EMPTY_4D = new Matrix4d();

    /* Temporary matrices that can be used to avoid allocations */
    public static final Matrix3f TEMP_3F = new Matrix3f();
    public static final Matrix3d TEMP_3D = new Matrix3d();
    public static final Matrix4f TEMP_4F = new Matrix4f();
    public static final Matrix4d TEMP_4D = new Matrix4d();

    private static final Matrix3f rotation = new Matrix3f();
    private static final Vector3f forward = new Vector3f();

    /** Reference for the plain (non-compatible) readbacks. */
    private static final Vector3f ZERO_REFERENCE = new Vector3f();

    /** {@code cos(y)} below this is treated as the exact gimbal pole. */
    private static final float POLE_EPSILON = 1.0E-4F;

    /**
     * Build a matrix taking each component of a transform from whichever matrix is named for it.
     */
    public static Matrix4f compose(Matrix4f position, Matrix4f rotation, Matrix4f scale)
    {
        Matrix3f basis = new Matrix3f();

        if (rotation == scale)
        {
            rotation.get3x3(basis);
        }
        else
        {
            Matrix3f rotationBasis = rotation.get3x3(new Matrix3f());
            Matrix3f scaleBasis = scale.get3x3(new Matrix3f());
            Vector3f axis = new Vector3f();
            Vector3f other = new Vector3f();

            for (int i = 0; i < 3; i++)
            {
                rotationBasis.getColumn(i, axis);
                scaleBasis.getColumn(i, other);

                float length = axis.length();

                if (length < 1E-6F)
                {
                    axis.set(i == 0 ? 1F : 0F, i == 1 ? 1F : 0F, i == 2 ? 1F : 0F);
                }
                else
                {
                    axis.mul(other.length() / length);
                }

                basis.setColumn(i, axis);
            }
        }

        return new Matrix4f().set(basis).setTranslation(position.getTranslation(new Vector3f()));
    }

    public static Vector3f rotate(Vector3f vector, float pitch, float yaw)
    {
        rotation.identity();
        rotation.rotateY(yaw);
        rotation.rotateX(pitch);
        rotation.transform(vector);

        return vector;
    }

    public static Vector3f rotation(float pitch, float yaw)
    {
        return rotate(forward.set(0, 0, 1), pitch, yaw);
    }

    public static Matrix3f direction(Vector3f forward)
    {
        Matrix3f direction = new Matrix3f();
        Vector3f right = new Vector3f(0, 1, 0);
        Vector3f up = new Vector3f(forward);

        if (right.equals(forward))
        {
            right.set(1, 0, 0);
        }

        right.cross(forward);
        up.cross(right);

        direction.m00 = right.x;
        direction.m01 = right.y;
        direction.m02 = right.z;
        direction.m10 = forward.x;
        direction.m11 = forward.y;
        direction.m12 = forward.z;
        direction.m20 = up.x;
        direction.m21 = up.y;
        direction.m22 = up.z;

        return direction;
    }

    public static Matrix4f lerp(Matrix4f a, Matrix4f b, float t)
    {
        return lerp(a, b, t, new Matrix4f());
    }

    public static Matrix4f lerp(Matrix4f a, Matrix4f b, float t, Matrix4f dest)
    {
        if (t == 0F) return dest.set(a);
        if (t == 1F) return dest.set(b);

        /* Reuse the signed-scale decomposition used by anchor rebasing. */
        Transform first = new Transform();
        Transform second = new Transform();

        first.rotationMode = second.rotationMode = RotationMode.QUATERNION;
        first.fromMatrix(a);
        second.fromMatrix(b);
        first.quat.normalize();
        second.quat.normalize();
        first.lerp(second, t);

        return first.setupMatrix(dest.identity());
    }

    public static String toString(Matrix3f m)
    {
        return m.m00() + ", " + m.m10() + ", " + m.m20() + "\n" +
            m.m01() + ", " + m.m11() + ", " + m.m21() + "\n" +
            m.m02() + ", " + m.m12() + ", " + m.m22();
    }

    public static String toString(Matrix4f m)
    {
        return m.m00() + ", " + m.m10() + ", " + m.m20() + ", " + m.m30() + "\n" +
            m.m01() + ", " + m.m11() + ", " + m.m21() + ", " + m.m31() + "\n" +
            m.m02() + ", " + m.m12() + ", " + m.m22() + ", " + m.m32() + "\n" +
            m.m03() + ", " + m.m13() + ", " + m.m23() + ", " + m.m33() + "\n";
    }

    public static Quaternionf toQuaternionZYXDegrees(float xDeg, float yDeg, float zDeg)
    {
        float x = (float) (xDeg * Math.PI / 180.0D);
        float y = (float) (yDeg * Math.PI / 180.0D);
        float z = (float) (zDeg * Math.PI / 180.0D);

        return new Quaternionf().rotationZYX(z, y, x);
    }

    public static Quaternionf toQuaternionZYXRadians(float x, float y, float z)
    {
        return new Quaternionf().rotationZYX(z, y, x);
    }

    public static Vector3f toEulerZYXDegrees(Quaternionf q)
    {
        return toEulerZYXRadians(q, new Vector3f()).mul((float) (180.0D / Math.PI));
    }

    /**
     * The principal ZYX euler angles (radians) of {@code q}, through robust readback.
     */
    public static Vector3f toEulerZYXRadians(Quaternionf q, Vector3f dest)
    {
        Matrix3f matrix = new Matrix3f().rotation(new Quaternionf(q).normalize());

        return eulerZYXRaw(matrix, ZERO_REFERENCE, dest);
    }

    /**
     * ZYX euler angles (radians) of {@code rotation}, continuous with {@code referenceRadians}.
     */
    public static Vector3f toCompatibleEulerZYXRadians(Quaternionf rotation, Vector3f referenceRadians, Vector3f dest)
    {
        Matrix3f matrix = new Matrix3f().rotation(new Quaternionf(rotation).normalize());

        return toCompatibleEulerZYXRadians(matrix, referenceRadians, dest);
    }

    public static Vector3f toCompatibleEulerZYXRadians(Matrix3f rotation, Vector3f referenceRadians, Vector3f dest)
    {
        return toCompatibleEulerZYXRadians(rotation, referenceRadians, referenceRadians, dest);
    }

    public static Vector3f toCompatibleEulerZYXRadians(Matrix3f rotation, Vector3f branchReferenceRadians, Vector3f windingReferenceRadians, Vector3f dest)
    {
        Vector3f raw = eulerZYXRaw(rotation, branchReferenceRadians, new Vector3f());

        return compatibleEulerZYX(raw, branchReferenceRadians, windingReferenceRadians, dest);
    }

    public static Vector3f toCompatibleEulerZYXDegrees(Quaternionf rotation, Vector3f referenceDegrees, Vector3f dest)
    {
        float toRad = (float) (Math.PI / 180.0D);
        Vector3f referenceRadians = new Vector3f(referenceDegrees).mul(toRad);

        return toCompatibleEulerZYXRadians(rotation, referenceRadians, dest).mul(1F / toRad);
    }

    private static Vector3f eulerZYXRaw(Matrix3f m, Vector3f reference, Vector3f dest)
    {
        float sy = Math.max(-1F, Math.min(1F, -m.m02));
        float cy = (float) Math.sqrt(1F - sy * sy);

        if (cy > POLE_EPSILON)
        {
            return dest.set(
                (float) Math.atan2(m.m12, m.m22),
                (float) Math.atan2(sy, cy),
                (float) Math.atan2(m.m01, m.m00)
            );
        }

        boolean north = sy > 0F;
        float determined = north
            ? (float) Math.atan2(m.m10, m.m20)
            : (float) Math.atan2(-m.m10, -m.m20);
        float combo = north ? reference.x - reference.z : reference.x + reference.z;
        float residual = wrapHalfTurn(determined - combo);

        return dest.set(
            reference.x + residual / 2F,
            north ? (float) Math.PI / 2F : (float) -Math.PI / 2F,
            north ? reference.z - residual / 2F : reference.z + residual / 2F
        );
    }

    private static Vector3f compatibleEulerZYX(Vector3f raw, Vector3f branchReference, Vector3f windingReference, Vector3f dest)
    {
        float halfTurn = (float) Math.PI;
        float fullTurn = halfTurn * 2F;

        float ax = unwrapNear(raw.x, branchReference.x, fullTurn);
        float ay = unwrapNear(raw.y, branchReference.y, fullTurn);
        float az = unwrapNear(raw.z, branchReference.z, fullTurn);

        float bx = unwrapNear(raw.x + halfTurn, branchReference.x, fullTurn);
        float by = unwrapNear(halfTurn - raw.y, branchReference.y, fullTurn);
        float bz = unwrapNear(raw.z + halfTurn, branchReference.z, fullTurn);

        boolean flip = offsetL1(bx, by, bz, branchReference) < offsetL1(ax, ay, az, branchReference);

        float x = flip ? raw.x + halfTurn : raw.x;
        float y = flip ? halfTurn - raw.y : raw.y;
        float z = flip ? raw.z + halfTurn : raw.z;

        return dest.set(
            unwrapNear(x, windingReference.x, fullTurn),
            unwrapNear(y, windingReference.y, fullTurn),
            unwrapNear(z, windingReference.z, fullTurn)
        );
    }

    private static float unwrapNear(float value, float reference, float period)
    {
        return value + Math.round((reference - value) / period) * period;
    }

    private static float wrapHalfTurn(float angle)
    {
        float fullTurn = (float) (Math.PI * 2.0D);

        return angle - Math.round(angle / fullTurn) * fullTurn;
    }

    private static float offsetL1(float x, float y, float z, Vector3f reference)
    {
        return Math.abs(x - reference.x) + Math.abs(y - reference.y) + Math.abs(z - reference.z);
    }

    public static Quaternionf toLocalRotationZYXDegrees(Vector3f rotateDeg)
    {
        return toQuaternionZYXDegrees(rotateDeg.x, rotateDeg.y, rotateDeg.z);
    }

    public static Quaternionf toLocalRotationZYXRadians(Vector3f rotate)
    {
        return toQuaternionZYXRadians(rotate.x, rotate.y, rotate.z);
    }

    private static Quaternionf unmirrorX(Matrix3f rotationMirrored)
    {
        Matrix3f mirror = new Matrix3f().scaling(-1F, 1F, 1F);
        Matrix3f rot = new Matrix3f(mirror).mul(rotationMirrored).mul(mirror);

        return new Quaternionf().setFromNormalized(rot);
    }

    public static Quaternionf fromToMirroredX(Vector3f restDirLocal, Vector3f desiredDirLocal)
    {
        Vector3f restM = new Vector3f(restDirLocal);
        Vector3f desM = new Vector3f(desiredDirLocal);

        restM.x = -restM.x;
        desM.x = -desM.x;

        restM.normalize();
        desM.normalize();

        Quaternionf qMir = new Quaternionf().rotationTo(restM, desM);

        return unmirrorX(new Matrix3f().set(qMir));
    }

    public static Quaternionf orientMirroredX(Vector3f restDir, Vector3f restNormal, Vector3f toDir, Vector3f toNormal)
    {
        Matrix3f rest = mirroredFrame(restDir, restNormal);
        Matrix3f to = mirroredFrame(toDir, toNormal);

        return unmirrorX(to.mul(rest.transpose()));
    }

    private static Matrix3f mirroredFrame(Vector3f dir, Vector3f normal)
    {
        Vector3f u = new Vector3f(-dir.x, dir.y, dir.z).normalize();
        Vector3f w = new Vector3f(u).cross(-normal.x, normal.y, normal.z);

        if (w.lengthSquared() < 1.0e-12f)
        {
            Vector3f ref = Math.abs(u.x) < 0.9F ? new Vector3f(1F, 0F, 0F) : new Vector3f(0F, 1F, 0F);

            w.set(u).cross(ref);
        }

        w.normalize();

        Vector3f v = new Vector3f(w).cross(u);
        Matrix3f m = new Matrix3f();

        m.m00 = u.x; m.m01 = u.y; m.m02 = u.z;
        m.m10 = v.x; m.m11 = v.y; m.m12 = v.z;
        m.m20 = w.x; m.m21 = w.y; m.m22 = w.z;

        return m;
    }

    public static Quaternionf twistAbout(Quaternionf q, Vector3f axis)
    {
        float dot = q.x * axis.x + q.y * axis.y + q.z * axis.z;
        Quaternionf twist = new Quaternionf(axis.x * dot, axis.y * dot, axis.z * dot, q.w);

        if (twist.lengthSquared() < 1.0e-12f)
        {
            return new Quaternionf();
        }

        return twist.normalize();
    }
}
