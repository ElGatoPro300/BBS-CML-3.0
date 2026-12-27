package mchorse.bbs_mod.modifiers.geometry;

/**
 * What a geometry modifier asks for in one evaluation, with its parameters already read. It knows nothing of the pose: {@link #prepare} is called
 * later, for each piece and draw, when it is known. It never changes, as the draws of a frame share it. Zero-UI.
 */
public interface GeometryEffect
{
    /**
     * How far back it needs to know the motion of the form, in ticks: 0 when it only has to know where it is, under 0 when it does not look at it. The body parts that go along need it as well, and their own
     * tables do not say so: the window of a tree of forms is the longest one in it.
     */
    default float motionWindow()
    {
        return -1F;
    }

    /** How much of that it needs to know in detail, in ticks: what is behind is only looked at from afar, and there are not as many moments of it. */
    default float motionDetail()
    {
        return this.motionWindow();
    }

    /**
     * What it asks for on the pieces that are there because of a limb, when that one has values of its own.
     *
     * @param limb the one of {@link mchorse.bbs_mod.modifiers.runtime.PieceReach.Piece}
     */
    default GeometryEffect of(String limb)
    {
        return this;
    }

    /**
     * Whether the body parts are as some more faces of what they hang from, whatever the scope is, so they do not get apart from its surface. What they do by themselves does not count then.
     */
    default boolean sticksBodyParts()
    {
        return false;
    }

    /**
     * Its result may only depend on the piece (its weight too), the context and the parameters, and never on what another effect does: it is what lets
     * the order of the stack decide how they add up, and a result be used again.
     *
     * @return the deform of the piece, or {@code null} when there is nothing to do to it
     */
    GeometryDeform prepare(GeometryPiece piece, GeometryContext context);
}
