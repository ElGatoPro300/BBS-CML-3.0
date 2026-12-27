package mchorse.bbs_mod.modifiers.geometry;

import org.joml.Matrix4f;

import java.util.function.DoubleSupplier;

/** What one effect does to one piece in one draw. Zero-UI. */
public interface GeometryDeform
{
    /**
     * @return the matrix that does it on all it is done to, in the space of the root of the form (it goes in front of the matrix of each bone), or
     *         {@code null} when only the points can tell. It is read and never changed
     */
    Matrix4f matrix();

    /**
     * The matrix that is the most alike, for what goes with the piece and cannot move its points: a form that is not made of faces (particles, a light), or that has too many.
     *
     * @return {@code null} when there is none, and then it does nothing to them
     */
    default Matrix4f nearest()
    {
        return this.matrix();
    }

    /**
     * What is done to one of the bones of the piece, when it is not the same for all of them.
     *
     * @return {@code null} when the bone stays as it is. Two bones it does the same to get the same one
     */
    default GeometryDeform of(String bone)
    {
        return this;
    }

    /**
     * The same for the faces of one form, with nothing stuck to them that is smaller than they can show. A body part takes what is done to what it hangs from, and has a size of its own.
     *
     * @param grain {@link GeometrySource#grain}; only asked when there is something like that
     */
    default GeometryDeform grained(DoubleSupplier grain)
    {
        return this;
    }

    /** Whether it has something to ask of the faces, with a matrix or without it: see {@link mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform}. */
    default boolean needsMesh()
    {
        return false;
    }
}
