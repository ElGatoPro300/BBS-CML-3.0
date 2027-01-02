package mchorse.bbs_mod.cubic;

import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One bone of a posable model, whichever kind of model it came from (Cubic or BOBJ).
 */
public interface RigBone
{
    String getBoneName();

    RigBone getParentBone();

    Transform getBoneTransform();

    Vector3f getRestTranslation();

    Quaternionf evaluatedRotation();

    void composeOrient(Quaternionf delta);

    Quaternionf getOrient();

    void setOrient(Quaternionf orient);

    boolean isRotationInDegrees();

    default Vector3f getChannelRotation(Vector3f dest)
    {
        dest.set(this.getBoneTransform().rotate);

        return this.isRotationInDegrees() ? dest.mul((float) (Math.PI / 180D)) : dest;
    }

    default void setChannelRotation(float x, float y, float z)
    {
        float factor = this.isRotationInDegrees() ? (float) (180D / Math.PI) : 1F;

        this.getBoneTransform().rotate.set(x * factor, y * factor, z * factor);
    }

    default Vector3f toCompatibleEuler(Vector3f dest)
    {
        Vector3f reference = this.getBoneTransform().rotate;

        return this.isRotationInDegrees()
            ? Matrices.toCompatibleEulerZYXDegrees(this.evaluatedRotation(), reference, dest)
            : Matrices.toCompatibleEulerZYXRadians(this.evaluatedRotation(), reference, dest);
    }

    default Quaternionf orientFromEuler(Vector3f euler)
    {
        return this.isRotationInDegrees()
            ? Matrices.toLocalRotationZYXDegrees(euler)
            : Matrices.toLocalRotationZYXRadians(euler);
    }

    default float fromDegrees()
    {
        return this.isRotationInDegrees() ? 1F : (float) (Math.PI / 180D);
    }

    default boolean usesWorldStretchOffset()
    {
        return !this.isRotationInDegrees();
    }

    /** What takes back from the bone the scale of the ones above, where its pivot is, or {@code null} when it has it. */
    Matrix4f createUnscaleMatrix();

    /** Whether the scale of its pose is all the scale it has, without the ones of the bones above. It lasts as long as the pose. */
    void setOwnScale(boolean ownScale);

    Vector3f getOffset();

    void setOffset(Vector3f offset);
}
