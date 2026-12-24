package mchorse.bbs_mod.modifiers.geometry;

import org.joml.Matrix4f;

/** What one effect does to one piece in one draw. Zero-UI. */
public interface GeometryDeform
{
    /**
     * @return the matrix that does it on the whole piece, in the space of the root of the form (it goes in front of the matrix of each bone), or
     *         {@code null} when only the points can tell. It is read and never changed
     */
    Matrix4f matrix();

    /**
     * The matrix that is the most alike, for what goes with the piece and cannot move its points: a body part, or a form that is not made of faces.
     *
     * @return {@code null} when there is none, and then it does nothing to them
     */
    default Matrix4f nearest()
    {
        return this.matrix();
    }

    /** Whether it has something to ask of the faces, with a matrix or without it: see {@link mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform}. */
    default boolean needsMesh()
    {
        return false;
    }
}
