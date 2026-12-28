package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.geometry.GeometryCarrier;

import java.util.List;
import java.util.Set;

/**
 * What a body part has to know of the lines of the form it hangs from ({@link MotionLines#above}). Zero-UI.
 *
 * @param handled the modifiers, by instance id, whose lines leave from the limb it hangs from with all that goes with it
 * @param apart   the ones that give it lines as a piece of its own
 * @param carrier that form, for what has to know how far it goes, or {@code null}
 */
public record MotionLinesAbove(Set<String> handled, List<MotionLinesTable.Entry> apart, GeometryCarrier carrier)
{
    /** For a form that hangs from none, or from one that draws it in an image of its own. */
    public static final MotionLinesAbove NONE = new MotionLinesAbove(Set.of(), List.of(), null);

    public MotionLinesAbove
    {
        handled = Set.copyOf(handled);
        apart = List.copyOf(apart);
    }

    /** The same for what hangs from a form that has no lines itself. */
    public MotionLinesAbove further()
    {
        return this.apart.isEmpty() ? this : new MotionLinesAbove(this.handled, List.of(), this.carrier);
    }
}
