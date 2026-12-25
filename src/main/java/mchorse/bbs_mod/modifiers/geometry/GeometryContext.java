package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.motion.MotionPaths;

/**
 * What the draw of a form offers to the effects. An effect that would need something it does not have does what it can with the rest, so no effect
 * asks for the type of form. Zero-UI.
 *
 * @param mesh    whether the points of the form can be moved one by one; if not, only a matrix is of use
 * @param motion  where the form comes from
 * @param carrier what a body part hangs from, or {@code null} for nothing, or for something whose shape no modifier changes
 */
public record GeometryContext(boolean mesh, MotionPaths motion, GeometryCarrier carrier)
{
    public GeometryContext(boolean mesh, MotionPaths motion)
    {
        this(mesh, motion, null);
    }

    public GeometryContext with(GeometryCarrier carrier)
    {
        return carrier == this.carrier ? this : new GeometryContext(this.mesh, this.motion, carrier);
    }
}
