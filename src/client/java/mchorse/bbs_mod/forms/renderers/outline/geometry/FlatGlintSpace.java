package mchorse.bbs_mod.forms.renderers.outline.geometry;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The space a flat form that faces the camera measures its glint in: the one of the form <b>before</b> it was turned to face the camera, so the Form mapping is a pattern fixed to the plane
 * of the form (it slides over the face when the view turns, as on any plane of the world) and not to the quad, which always has the same side to the camera and so showed a pattern that did not
 * move. The quad itself is drawn with the matrix of its stack as it is; only the mapping of the glint reads this one.
 *
 * @param pre      the position matrix of the form before it faced the camera (the same as {@code position} when it does not)
 * @param position the position matrix the quad is drawn with
 */
public record FlatGlintSpace(Matrix4f pre, Matrix4f position)
{
    public static FlatGlintSpace of(Matrix4f pre, Matrix4f position)
    {
        return new FlatGlintSpace(new Matrix4f(pre), new Matrix4f(position));
    }

    /** @return the matrix that takes a position of the view to the space of the form that measures the glint (read when the glint is drawn: the view is the one of that moment) */
    public Matrix4f viewToForm()
    {
        return new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(this.pre).invert();
    }

    /** @return the matrix that takes a position the quad writes (already placed by its matrix) back to that space, for the program of a shader pack */
    public Matrix4f toForm()
    {
        return new Matrix4f(this.pre).invert();
    }

    /**
     * @return the matrix that takes a normal written in the space of the position matrix of the quad to the one the glint program must receive: the program applies the normal matrix of the
     *         view to it and, with the matrix of the view to the form given ({@code GlintModelPass#withViewToForm}), reads the result in the space that measures the pattern
     */
    public Matrix3f fromPosition()
    {
        Matrix3f view = new Matrix3f(RenderSystem.getModelViewMatrixCopy());
        Matrix3f turn = new Matrix3f(this.pre);

        if (Math.abs(view.determinant()) < 1.0E-8F || Math.abs(turn.determinant()) < 1.0E-8F)
        {
            return new Matrix3f();
        }

        /* The program multiplies by the normal matrix of the view (the inverse transpose of its rotation): the normal it gets is that matrix undone */
        Matrix3f viewNormal = new Matrix3f(view).invert().transpose();

        return viewNormal.invert().mul(turn.invert());
    }

    /** @return the same for a normal of the quad as it is in its own plane (the one of its face, local) */
    public Matrix3f fromLocal()
    {
        return this.fromPosition().mul(new Matrix3f(this.position));
    }
}
