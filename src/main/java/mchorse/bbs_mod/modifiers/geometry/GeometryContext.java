package mchorse.bbs_mod.modifiers.geometry;

/**
 * What the draw of a form offers to the effects. An effect that would need something it does not have does what it can with the rest, so no effect
 * asks for the type of form. Zero-UI.
 *
 * @param mesh whether the points of the form can be moved one by one; if not, only a matrix is of use
 */
public record GeometryContext(boolean mesh)
{
    /** A draw that takes a matrix and nothing else. */
    public static final GeometryContext MATRIX = new GeometryContext(false);
}
