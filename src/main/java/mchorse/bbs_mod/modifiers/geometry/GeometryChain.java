package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.UnaryOperator;

/**
 * Everything the stack does to the shape of a bone in one draw, in order. It belongs to a bone and not to a piece, as two modifiers can group the same
 * bones in different pieces. Zero-UI.
 */
public final class GeometryChain
{
    private final List<GeometryDeform> deforms;
    private final Matrix4f matrix;
    private final Matrix4f nearest;

    /** @param before what was done to the bone until now, or {@code null} for the first deform */
    GeometryChain(GeometryChain before, GeometryDeform deform)
    {
        List<GeometryDeform> deforms = new ArrayList<>(before == null ? List.of() : before.deforms);

        deforms.add(deform);

        this.deforms = List.copyOf(deforms);
        this.matrix = join(before, deform.matrix());
        this.nearest = nearest(before, deform);
    }

    /** What is done to something that has only one thing done to it. */
    public static GeometryChain of(GeometryDeform deform)
    {
        return new GeometryChain(null, deform);
    }

    private static Matrix4f nearest(GeometryChain before, GeometryDeform deform)
    {
        Matrix4f nearest = deform.nearest();

        if (before == null || before.nearest == null)
        {
            return nearest;
        }

        return nearest == null ? before.nearest : new Matrix4f(nearest).mul(before.nearest);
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

    /** @return the same with each deform as {@link GeometryDeform#grained} gives it */
    public GeometryChain grained(DoubleSupplier grain)
    {
        GeometryChain chain = null;

        for (GeometryDeform deform : this.deforms)
        {
            chain = new GeometryChain(chain, deform.grained(grain));
        }

        return chain;
    }

    /**
     * @param changed gives what goes in the place of each deform, or {@code null} for nothing
     * @return the chain of all of them, or {@code null} when none is left
     */
    public GeometryChain each(UnaryOperator<GeometryDeform> changed)
    {
        GeometryChain chain = null;

        for (GeometryDeform deform : this.deforms)
        {
            GeometryDeform given = changed.apply(deform);

            chain = given == null ? chain : new GeometryChain(chain, given);
        }

        return chain;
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

    /** Whether some of them leaves blocks out. */
    public boolean choosesBlocks()
    {
        return this.deforms.stream().anyMatch((deform) -> deform instanceof MeshDeform mesh && mesh.choosesBlocks());
    }

    /**
     * @return the one matrix that does the same as all of them, in the space of the root of the form (it goes in front of the matrix of the bone), or
     *         {@code null} when some of them needs the points. It is read and never changed
     */
    public Matrix4f matrix()
    {
        return this.matrix;
    }

    /**
     * @return the matrix that is the most alike, which is {@link #matrix} when there is one: for what is drawn with the bone and cannot move its points.
     *         {@code null} when nothing is done to it
     */
    public Matrix4f nearest()
    {
        return this.nearest;
    }
}
