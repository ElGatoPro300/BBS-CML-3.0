package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;

import java.util.List;

/**
 * What holds an actor somewhere other than where its movement puts it.
 *
 * @param constraints what its constraints ask for after its anchor, in their order
 */
public record ActorHold(Anchor anchor, List<ConstraintRequest> constraints)
{
    public ActorHold(Anchor anchor)
    {
        this(anchor, List.of());
    }

    /** Whether something turns it besides its anchor, which leaves the view of a first person alone. */
    public boolean turns()
    {
        return !this.constraints.isEmpty();
    }

    /** The same with other constraints: the ones of another moment. */
    public ActorHold with(List<ConstraintRequest> constraints)
    {
        return new ActorHold(this.anchor, constraints);
    }

    /** The same with another anchor and without constraints: where the anchor alone puts it. */
    public ActorHold with(Anchor anchor)
    {
        return new ActorHold(anchor);
    }
}
