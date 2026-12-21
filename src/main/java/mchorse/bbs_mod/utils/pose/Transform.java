package mchorse.bbs_mod.utils.pose;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.AutoBezier;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class Transform implements IMapSerializable
{
    private static final Vector3f DEFAULT_SCALE = new Vector3f(1F, 1F, 1F);

    public static final Transform DEFAULT = new Transform();

    public final Vector3f translate = new Vector3f();
    public final Vector3f scale = new Vector3f(DEFAULT_SCALE);

    /**
     * How this transform stores its rotation, Blender-style per-bone
     * {@code rotation_mode}. {@link RotationMode#EULER} uses {@link #rotate}
     * (keeps &gt;360° spins and per-component curves); {@link RotationMode#QUATERNION}
     * uses {@link #quat} (no gimbal lock).
     */
    public RotationMode rotationMode = RotationMode.EULER;

    public final Vector3f rotate = new Vector3f();
    /** Independent local Euler rotation applied after the primary rotation, in radians. */
    public final Vector3f rotate2 = new Vector3f();

    /** The rotation when {@link #rotationMode} is {@link RotationMode#QUATERNION}; identity otherwise. */
    public final Quaternionf quat = new Quaternionf();

    public final Vector3f pivot = new Vector3f();

    public void lerp(Transform transform, float a)
    {
        this.translate.lerp(transform.translate, a);
        this.scale.lerp(transform.scale, a);
        this.lerpRotation(transform, a);
        this.pivot.lerp(transform.pivot, a);
    }

    /**
     * Blend this transform's rotation toward {@code transform}'s by {@code a}, mode-aware.
     */
    public void lerpRotation(Transform transform, float a)
    {
        if (this.rotationMode == RotationMode.QUATERNION || transform.rotationMode == RotationMode.QUATERNION)
        {
            this.quat.set(this.createPrimaryRotation()).slerp(transform.createPrimaryRotation(), a);
            this.rotationMode = RotationMode.QUATERNION;
        }
        else
        {
            this.rotate.lerp(transform.rotate, a);
        }
        this.rotate2.lerp(transform.rotate2, a);
    }

    public void lerp(Transform preA, Transform a, Transform b, Transform postB, IInterp interp, float x)
    {
        this.lerp(this.translate, preA.translate, a.translate, b.translate, postB.translate, interp, x);
        this.lerp(this.scale, preA.scale, a.scale, b.scale, postB.scale, interp, x);
        this.lerp(this.pivot, preA.pivot, a.pivot, b.pivot, postB.pivot, interp, x);
        this.lerp(this.rotate2, preA.rotate2, a.rotate2, b.rotate2, postB.rotate2, interp, x);

        if (a.rotationMode == RotationMode.QUATERNION || b.rotationMode == RotationMode.QUATERNION)
        {
            this.interpolateQuat(preA, a, b, postB,
                (pre, av, bv, post) -> interp.interpolate(IInterp.context.set(pre, av, bv, post, x)));
        }
        else
        {
            this.lerp(this.rotate, eulerControl(preA, a.rotate), a.rotate, b.rotate, eulerControl(postB, b.rotate), interp, x);
            this.rotationMode = RotationMode.EULER;
        }
    }

    protected void lerp(Vector3f target, Vector3f preA, Vector3f a, Vector3f b, Vector3f postB, IInterp interp, float x)
    {
        target.x = (float) interp.interpolate(IInterp.context.set(preA.x, a.x, b.x, postB.x, x));
        target.y = (float) interp.interpolate(IInterp.context.set(preA.y, a.y, b.y, postB.y, x));
        target.z = (float) interp.interpolate(IInterp.context.set(preA.z, a.z, b.z, postB.z, x));
    }

    public void autoLerp(Transform preA, Transform a, Transform b, Transform postB, float pt, float at, float bt, float qt, boolean clamped, float x)
    {
        this.autoLerp(this.translate, preA.translate, a.translate, b.translate, postB.translate, pt, at, bt, qt, clamped, x);
        this.autoLerp(this.scale, preA.scale, a.scale, b.scale, postB.scale, pt, at, bt, qt, clamped, x);
        this.autoLerp(this.pivot, preA.pivot, a.pivot, b.pivot, postB.pivot, pt, at, bt, qt, clamped, x);
        this.autoLerp(this.rotate2, preA.rotate2, a.rotate2, b.rotate2, postB.rotate2, pt, at, bt, qt, clamped, x);

        if (a.rotationMode == RotationMode.QUATERNION || b.rotationMode == RotationMode.QUATERNION)
        {
            this.interpolateQuat(preA, a, b, postB,
                (pre, av, bv, post) -> AutoBezier.get(pre, av, bv, post, pt, at, bt, qt, clamped, x));
        }
        else
        {
            this.autoLerp(this.rotate, eulerControl(preA, a.rotate), a.rotate, b.rotate, eulerControl(postB, b.rotate), pt, at, bt, qt, clamped, x);
            this.rotationMode = RotationMode.EULER;
        }
    }

    private static Vector3f eulerControl(Transform t, Vector3f ref)
    {
        return t.rotationMode == RotationMode.QUATERNION
            ? Matrices.toCompatibleEulerZYXRadians(t.quat, ref, new Vector3f())
            : t.rotate;
    }

    protected void autoLerp(Vector3f target, Vector3f preA, Vector3f a, Vector3f b, Vector3f postB, float pt, float at, float bt, float qt, boolean clamped, float x)
    {
        target.x = (float) AutoBezier.get(preA.x, a.x, b.x, postB.x, pt, at, bt, qt, clamped, x);
        target.y = (float) AutoBezier.get(preA.y, a.y, b.y, postB.y, pt, at, bt, qt, clamped, x);
        target.z = (float) AutoBezier.get(preA.z, a.z, b.z, postB.z, pt, at, bt, qt, clamped, x);
    }

    private void interpolateQuat(Transform preA, Transform a, Transform b, Transform postB, QuatComponent kernel)
    {
        Quaternionf qpre = preA.createPrimaryRotation();
        Quaternionf qa = a.createPrimaryRotation();
        Quaternionf qb = b.createPrimaryRotation();
        Quaternionf qpost = postB.createPrimaryRotation();

        if (qb.dot(qa) < 0F) negate(qb);
        if (qpre.dot(qa) < 0F) negate(qpre);
        if (qpost.dot(qb) < 0F) negate(qpost);

        this.quat.set(
            (float) kernel.get(qpre.x, qa.x, qb.x, qpost.x),
            (float) kernel.get(qpre.y, qa.y, qb.y, qpost.y),
            (float) kernel.get(qpre.z, qa.z, qb.z, qpost.z),
            (float) kernel.get(qpre.w, qa.w, qb.w, qpost.w)
        ).normalize();
        this.rotationMode = RotationMode.QUATERNION;
    }

    private static void negate(Quaternionf q)
    {
        q.set(-q.x, -q.y, -q.z, -q.w);
    }

    @FunctionalInterface
    private interface QuatComponent
    {
        double get(float preA, float a, float b, float postB);
    }

    public void add(Transform transform)
    {
        this.translate.add(transform.translate);
        this.scale.mul(transform.scale);
        this.addRotation(transform);
        this.pivot.add(transform.pivot);
    }

    public void addRotation(Transform transform)
    {
        if (this.rotationMode == RotationMode.QUATERNION || transform.rotationMode == RotationMode.QUATERNION)
        {
            this.quat.set(this.createPrimaryRotation()).mul(transform.createPrimaryRotation());
            this.rotationMode = RotationMode.QUATERNION;
        }
        else
        {
            this.rotate.add(transform.rotate);
        }
        this.rotate2.add(transform.rotate2);
    }

    public void identity()
    {
        this.translate.set(0, 0, 0);
        this.scale.set(1, 1, 1);
        this.rotate.set(0, 0, 0);
        this.rotate2.zero();
        this.quat.identity();
        this.rotationMode = RotationMode.EULER;
        this.pivot.set(0, 0, 0);
    }

    public void resetRotation()
    {
        this.rotate.set(0, 0, 0);
        this.quat.identity();
    }

    public void mirrorX()
    {
        this.rotate2.mul(1F, -1F, -1F);
        this.translate.mul(-1F, 1F, 1F);
        this.pivot.mul(-1F, 1F, 1F);

        if (this.rotationMode == RotationMode.QUATERNION)
        {
            this.quat.set(this.quat.x, -this.quat.y, -this.quat.z, this.quat.w);
        }
        else
        {
            this.rotate.mul(1F, -1F, -1F);
        }
    }

    public Quaternionf createRotation()
    {
        Quaternionf primary = this.createPrimaryRotation();
        if (this.rotate2.x != 0F || this.rotate2.y != 0F || this.rotate2.z != 0F)
        {
            primary.mul(Matrices.toQuaternionZYXRadians(this.rotate2.x, this.rotate2.y, this.rotate2.z));
        }
        return primary;
    }

    public Quaternionf createPrimaryRotation()
    {
        return this.rotationMode == RotationMode.QUATERNION
            ? new Quaternionf(this.quat)
            : Matrices.toQuaternionZYXRadians(this.rotate.x, this.rotate.y, this.rotate.z);
    }

    /** ModelGroup stores both Euler rows in degrees; regular transforms use radians. */
    public Quaternionf createRotationDegrees()
    {
        Quaternionf primary = this.rotationMode == RotationMode.QUATERNION ? new Quaternionf(this.quat)
            : Matrices.toQuaternionZYXDegrees(this.rotate.x, this.rotate.y, this.rotate.z);
        if (this.rotate2.x != 0F || this.rotate2.y != 0F || this.rotate2.z != 0F)
        {
            primary.mul(Matrices.toQuaternionZYXDegrees(this.rotate2.x, this.rotate2.y, this.rotate2.z));
        }
        return primary;
    }

    public boolean isModeEuler()
    {
        return this.rotationMode == RotationMode.EULER;
    }

    public boolean isModeQuaternion()
    {
        return this.rotationMode == RotationMode.QUATERNION;
    }

    public void setModeQuaternion()
    {
        if (this.rotationMode != RotationMode.QUATERNION)
        {
            this.quat.set(Matrices.toQuaternionZYXRadians(this.rotate.x, this.rotate.y, this.rotate.z));
            this.rotationMode = RotationMode.QUATERNION;
        }
    }

    public void setModeEuler()
    {
        if (this.rotationMode != RotationMode.EULER)
        {
            Matrices.toCompatibleEulerZYXRadians(this.quat, this.rotate, this.rotate);
            this.rotationMode = RotationMode.EULER;
        }
    }

    public Vector3f getEulerRotation(Vector3f dest)
    {
        if (this.rotationMode == RotationMode.QUATERNION)
        {
            return Matrices.toEulerZYXRadians(this.quat, dest);
        }

        return dest.set(this.rotate);
    }

    public Matrix3f createRotationMatrix()
    {
        return new Matrix3f().rotation(this.createRotation());
    }

    public Matrix4f createMatrix()
    {
        return this.setupMatrix(new Matrix4f());
    }

    public Matrix4f setupMatrix(Matrix4f matrix)
    {
        matrix.translate(this.translate);

        if (this.pivot.x != 0F || this.pivot.y != 0F || this.pivot.z != 0F)
        {
            matrix.translate(this.pivot);
        }

        matrix.rotate(this.createRotation());
        matrix.scale(this.scale);

        if (this.pivot.x != 0F || this.pivot.y != 0F || this.pivot.z != 0F)
        {
            matrix.translate(-this.pivot.x, -this.pivot.y, -this.pivot.z);
        }

        return matrix;
    }

    public void fromMatrix(Matrix4f matrix)
    {
        Matrix3f basis = matrix.get3x3(new Matrix3f());
        Vector3f axis = new Vector3f();

        this.translate.set(matrix.m30(), matrix.m31(), matrix.m32());
        this.scale.set(
            basis.getColumn(0, axis).length(),
            basis.getColumn(1, axis).length(),
            basis.getColumn(2, axis).length()
        );

        if (basis.determinant() < 0F)
        {
            this.scale.x = -this.scale.x;
        }

        for (int i = 0; i < 3; i++)
        {
            float length = i == 0 ? this.scale.x : (i == 1 ? this.scale.y : this.scale.z);

            if (Math.abs(length) < 1E-6F)
            {
                axis.set(i == 0 ? 1F : 0F, i == 1 ? 1F : 0F, i == 2 ? 1F : 0F);
            }
            else
            {
                basis.getColumn(i, axis).div(length);
            }

            basis.setColumn(i, axis);
        }

        Quaternionf rotation = new Quaternionf().setFromNormalized(basis);
        rotation.mul(Matrices.toQuaternionZYXRadians(this.rotate2.x, this.rotate2.y, this.rotate2.z).conjugate());

        if (this.rotationMode == RotationMode.QUATERNION)
        {
            this.quat.set(rotation);
        }
        else
        {
            Matrices.toCompatibleEulerZYXRadians(rotation, this.rotate, this.rotate);
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        if (super.equals(obj))
        {
            return true;
        }

        if (obj instanceof Transform)
        {
            Transform transform = (Transform) obj;

            if (this.rotationMode != transform.rotationMode
                || !this.translate.equals(transform.translate)
                || !this.scale.equals(transform.scale)
                || !this.rotate2.equals(transform.rotate2)
                || !this.pivot.equals(transform.pivot))
            {
                return false;
            }

            return this.rotationMode == RotationMode.QUATERNION
                ? this.quat.equals(transform.quat)
                : this.rotate.equals(transform.rotate);
        }

        return false;
    }

    public int contentHash()
    {
        int hash = this.translate.hashCode();

        hash = 31 * hash + this.scale.hashCode();
        hash = 31 * hash + this.rotate.hashCode();
        hash = 31 * hash + this.rotate2.hashCode();
        hash = 31 * hash + this.quat.hashCode();
        hash = 31 * hash + this.pivot.hashCode();
        hash = 31 * hash + this.rotationMode.ordinal();

        return hash;
    }

    public Transform copy()
    {
        Transform transform = new Transform();

        transform.copy(this);

        return transform;
    }

    public void copy(Transform transform)
    {
        this.translate.set(transform.translate);
        this.scale.set(transform.scale);
        this.rotate.set(transform.rotate);
        this.rotate2.set(transform.rotate2);
        this.quat.set(transform.quat);
        this.rotationMode = transform.rotationMode;
        this.pivot.set(transform.pivot);
    }

    public boolean isDefault()
    {
        return this.equals(DEFAULT);
    }

    public void toRad()
    {
        this.rotate2.mul(MathUtils.toRad(1F));
        this.rotate.x = MathUtils.toRad(this.rotate.x);
        this.rotate.y = MathUtils.toRad(this.rotate.y);
        this.rotate.z = MathUtils.toRad(this.rotate.z);
    }

    public void toDeg()
    {
        this.rotate2.mul(MathUtils.toDeg(1F));
        this.rotate.x = MathUtils.toDeg(this.rotate.x);
        this.rotate.y = MathUtils.toDeg(this.rotate.y);
        this.rotate.z = MathUtils.toDeg(this.rotate.z);
    }

    @Override
    public void toData(MapType data)
    {
        if (!this.isDefault())
        {
            data.put("t", DataStorageUtils.vector3fToData(this.translate));
            data.put("s", DataStorageUtils.vector3fToData(this.scale));
            if (this.rotate2.x != 0F || this.rotate2.y != 0F || this.rotate2.z != 0F)
            {
                data.put("r2", DataStorageUtils.vector3fToData(this.rotate2));
            }

            if (this.rotationMode == RotationMode.QUATERNION)
            {
                data.put("q", DataStorageUtils.quaternionfToData(this.quat));
            }
            else
            {
                data.put("r", DataStorageUtils.vector3fToData(this.rotate));
            }

            if (this.pivot.x != 0F || this.pivot.y != 0F || this.pivot.z != 0F)
            {
                data.put("p", DataStorageUtils.vector3fToData(this.pivot));
            }
        }
    }

    @Override
    public void fromData(MapType data)
    {
        this.identity();

        this.translate.set(DataStorageUtils.vector3fFromData(data.getList("t")));
        this.scale.set(DataStorageUtils.vector3fFromData(data.getList("s"), DEFAULT_SCALE));
        this.rotate2.set(DataStorageUtils.vector3fFromData(data.getList("r2")));

        if (data.has("p"))
        {
            this.pivot.set(DataStorageUtils.vector3fFromData(data.getList("p")));
        }

        if (data.has("q"))
        {
            this.rotationMode = RotationMode.QUATERNION;
            this.quat.set(DataStorageUtils.quaternionfFromData(data.getList("q")));
        }
        else
        {
            this.rotationMode = RotationMode.EULER;
            this.rotate.set(DataStorageUtils.vector3fFromData(data.getList("r")));

        }
    }

    public enum RotationMode
    {
        EULER, QUATERNION
    }
}
