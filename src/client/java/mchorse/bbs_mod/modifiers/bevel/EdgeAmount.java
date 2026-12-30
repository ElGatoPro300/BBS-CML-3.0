package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.cubic.round.CubeRounding;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * How much the edges of what is drawn next are rounded.
 *
 * @param radius   how far from the edge it starts, in blocks of the form
 * @param segments faces from each side of an edge to its middle
 * @param toForm   from where it is drawn to the form
 */
public record EdgeAmount(float radius, int segments, Matrix3f toForm)
{
    /**
     * @param size in pixels
     * @param root where the form is drawn
     * @return {@code null} for nothing
     */
    public static EdgeAmount of(float size, int segments, Matrix4f root)
    {
        Matrix3f toForm = root.get3x3(new Matrix3f()).invert();

        return size > 0F && toForm.isFinite() ? new EdgeAmount(size / 16F, segments, toForm) : null;
    }

    /**
     * The rounding of a box that is known, for what goes around it.
     *
     * @param matrix where the box is drawn
     * @param sharp  the sides that have no face
     * @return the rounding in the space of the box, or {@code null} when there is nothing to round
     */
    public CubeRounding of(Vector3f min, Vector3f max, Matrix4f matrix, boolean[] sharp)
    {
        float scale = (float) Math.cbrt(Math.abs(matrix.get3x3(new Matrix3f()).mulLocal(this.toForm).determinant()));

        return scale > 0F ? CubeRounding.of(min, max, this.radius / scale, this.segments, sharp) : null;
    }
}
