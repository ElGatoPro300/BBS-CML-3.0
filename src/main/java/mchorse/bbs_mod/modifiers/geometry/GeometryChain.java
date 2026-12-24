package mchorse.bbs_mod.modifiers.geometry;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the stack does to the shape of a bone in one draw, in order. It belongs to a bone and not to a piece, as two modifiers can group the same
 * bones in different pieces. Zero-UI.
 */
public final class GeometryChain
{
    private final List<GeometryDeform> deforms;
    private final Matrix4f matrix;

    /** @param before what was done to the bone until now, or {@code null} for the first deform */
    GeometryChain(GeometryChain before, GeometryDeform deform)
    {
        List<GeometryDeform> deforms = new ArrayList<>(before == null ? List.of() : before.deforms);

        deforms.add(deform);

        this.deforms = List.copyOf(deforms);
        this.matrix = join(before, deform.matrix());
    }

    /** A deform acts on what the ones before it left, so its matrix goes in front of theirs. */
    private static Matrix4f join(GeometryChain before, Matrix4f matrix)
    {
        if (before == null || matrix == null)
        {
            return matrix;
        }

        return before.matrix == null ? null : new Matrix4f(matrix).mul(before.matrix);
    }

    /** @return the deforms, in the order they act; there is at least one */
    public List<GeometryDeform> deforms()
    {
        return this.deforms;
    }

    /** Whether some of them moves points or leaves cells out, so the matrix is not all there is to do. */
    public boolean needsMesh()
    {
        for (GeometryDeform deform : this.deforms)
        {
            if (deform.needsMesh())
            {
                return true;
            }
        }

        return false;
    }

    /**
     * @return the one matrix that does the same as all of them, in the space of the root of the form (it goes in front of the matrix of the bone), or
     *         {@code null} when some of them needs the points. It is read and never changed
     */
    public Matrix4f matrix()
    {
        return this.matrix;
    }
}
