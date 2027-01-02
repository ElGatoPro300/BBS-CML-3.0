package mchorse.bbs_mod.forms.renderers.utils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * @param attachment where what is attached to the bone goes: {@code matrix}, or for a limb that bends the same point moved
 *     with the half that turns. The gizmos and the pivots stay on {@code matrix}
 * @param move what the pose moves the bone by, or {@code null} for nothing
 */
public record MatrixCacheEntry(Matrix4f matrix, Matrix4f origin, Vector3f evaluatedRotation, Matrix4f attachment, BoneMove move)
{
    public MatrixCacheEntry
    {
        attachment = attachment == null ? matrix : attachment;
    }

    public MatrixCacheEntry(Matrix4f matrix, Matrix4f origin, Vector3f evaluatedRotation, Matrix4f attachment)
    {
        this(matrix, origin, evaluatedRotation, attachment, null);
    }

    public MatrixCacheEntry(Matrix4f matrix, Matrix4f origin, Vector3f evaluatedRotation)
    {
        this(matrix, origin, evaluatedRotation, null, null);
    }

    public MatrixCacheEntry(Matrix4f matrix, Matrix4f origin)
    {
        this(matrix, origin, null);
    }

    /** Whether what is attached to the bone does not go at the bone itself. */
    public boolean hasOwnAttachment()
    {
        return this.attachment != this.matrix;
    }
}
