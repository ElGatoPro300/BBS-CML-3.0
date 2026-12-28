package mchorse.bbs_mod.modifiers.geometry;

import java.util.List;
import java.util.Set;

/**
 * What the modifiers of the form a body part hangs from do about it ({@link GeometryChains#above}). Zero-UI.
 *
 * @param handled the modifiers, by instance id, that already count on it through the limb it hangs from. The body part does not do them again when it, or
 *                a limb of it, was chosen too: a limb chosen inside another joins it
 * @param apart   the effects it takes from that limb as a piece of its own
 * @param along   what is done to the points of that limb, and to its own after everything else, or {@code null}. When a matrix is all there is to do, it is in front of the one that places it
 *                and not here
 * @param carrier the form itself, for what has to know how far it goes, or {@code null}
 * @param stuck   whether it is on the surface of what it hangs from, so the effects that stick the body parts are in {@code along} in every scope
 */
public record GeometryAbove(Set<String> handled, List<GeometryTable.Entry> apart, GeometryDeform along, GeometryCarrier carrier, boolean stuck)
{
    /** For a form that hangs from none, or from one that draws it in an image of its own. */
    public static final GeometryAbove NONE = new GeometryAbove(Set.of(), List.of(), null, null, false);

    public GeometryAbove
    {
        handled = Set.copyOf(handled);
        apart = List.copyOf(apart);
    }

    public GeometryAbove with(GeometryDeform along)
    {
        return along == this.along ? this : new GeometryAbove(this.handled, this.apart, along, this.carrier, this.stuck);
    }

    /**
     * @return the same with only what some modifiers do, or this one when it is everything. What is done to the points of the limb is of all of them at once, so it is only there when they all are
     */
    public GeometryAbove only(Set<String> modifiers)
    {
        if (modifiers.containsAll(this.handled))
        {
            return this;
        }

        return new GeometryAbove(this.handled, this.apart.stream().filter((entry) -> modifiers.contains(entry.modifier())).toList(), null, this.carrier, this.stuck);
    }

    /** Whether it has nothing to say, so a body part with no geometry modifier of its own is drawn as it is. */
    public boolean isNone()
    {
        return this.handled.isEmpty() && this.along == null;
    }
}
